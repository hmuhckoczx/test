package edu.campus.qa.service;

import edu.campus.qa.common.MiniJson;
import edu.campus.qa.generate.Guard;
import edu.campus.qa.generate.MockModel;
import edu.campus.qa.knowledge.KnowledgeStore;
import edu.campus.qa.retrieve.Hit;
import edu.campus.qa.retrieve.Retriever;
import edu.campus.qa.retrieve.SearchResult;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 问答服务门面：一次提问的主链路。
 * 接入层只依赖这个门面，不直接碰 store / retriever；检索层不知道缓存与门禁的存在。
 */
public final class QAService {
    private static final List<String> HANDOFF_WORDS = Arrays.asList("投诉", "人工", "找老师", "领导", "举报");
    private static final String CORPUS_PATH = "corpus/campus_docs.json";

    private final KnowledgeStore store;
    private final MockModel model = new MockModel();
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final Cache cache = new Cache(512, 600_000L);

    public QAService() {
        this.store = new KnowledgeStore();
        this.store.reload(CORPUS_PATH);
    }

    /** 供管理接口热更新语料 */
    public String reload(String json) {
        String v = store.reloadFromPayload(json);
        cache.clear();
        return v;
    }

    public Map<String, Object> stats() { return store.stats(); }

    public Session session(String sessionId, Set<String> roles) {
        Session sess = sessions.get(sessionId);
        if (sess == null) {
            Session created = new Session(sessionId, roles);
            Session existing = sessions.putIfAbsent(sessionId, created);
            sess = existing == null ? created : existing;
        }
        if (roles != null && !roles.isEmpty()) sess.setRoles(roles);
        return sess;
    }

    public List<Map<String, Object>> sessionHistory(String sessionId) {
        Session sess = sessions.get(sessionId);
        if (sess == null) return new ArrayList<>();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Session.Turn t : sess.getTurns()) out.add(t.toMap());
        return out;
    }

    public void resetSession(String sessionId) { sessions.remove(sessionId); }

    public Answer ask(String question, String sessionId, Set<String> roles) {
        long started = System.nanoTime();
        Tracer tracer = new Tracer();
        Answer ans = new Answer();
        if (roles == null || roles.isEmpty()) roles = Collections.singleton("student");
        ans.roles.addAll(roles);
        Session sess = session(sessionId, roles);

        // 1) 输入门禁
        tracer.mark("guard_start");
        Guard.Verdict verdict = Guard.checkInput(question);
        tracer.mark("guard");
        if (!verdict.allowed) {
            return finish(ans("该问题无法处理，已转人工。", true, verdict.reason), started, tracer);
        }

        // 2) 查询改写（多轮指代 / 口语归一）
        String rewritten = sess.rewrite(question);
        ans.rewritten = rewritten;
        tracer.mark("rewrite");

        // 3) 转人工
        if (containsAny(rewritten, HANDOFF_WORDS)) {
            Answer a = ans("已为你转接人工服务，并附上本次会话摘要。", false, "转人工");
            sess.remember(question, rewritten, a.text);
            return finish(a, started, tracer);
        }

        // 4) 缓存查询（key 带角色与索引版本）
        String key = cacheKey(rewritten, roles, store.getVersion());
        Answer cached = cache.get(key);
        if (cached != null) {
            cached.cacheHit = true;
            cached.latencyMs = ms(started);
            cached.rewritten = rewritten;
            cached.roles.addAll(roles);
            return finish(cached, started, tracer, true);
        }

        // 5) 检索：双路召回 + RRF + 过滤 + 重排
        tracer.mark("retrieve_start");
        Retriever retriever = new Retriever(store.getIndex());
        SearchResult result = retriever.search(rewritten, roles, java.time.LocalDate.now(), 5, question);
        tracer.mark("retrieve");

        // 6) 权限受限：被挡候选排名高于可见候选
        if (result.isBlockedOut()) {
            StringBuilder sb = new StringBuilder();
            for (String r : roles) sb.append(r).append('/');
            String joined = String.join("/", roles);
            Answer a = ans("该问题的相关资料不在你的查阅范围内（当前身份：" + joined
                    + "），建议联系对应部门或转人工确认。", true, "权限受限");
            sess.remember(question, rewritten, a.text);
            return finish(a, started, tracer);
        }

        // 7) 空召回
        if (result.getHits().isEmpty()) {
            Answer a = ans("知识库中没有与问题匹配的内容，建议转人工确认。", true, "空召回");
            sess.remember(question, rewritten, a.text);
            return finish(a, started, tracer);
        }

        // 8) 置信拒答
        Hit top = result.getHits().get(0);
        Guard.Refusal refusal = Guard.shouldRefuse(top.signal("confidence"), result.getBm25Top());
        if (refusal.refused) {
            Answer a = ans("暂未找到明确依据，为避免误导不作推测，建议转人工确认。", true, refusal.reason);
            a.score = top.getScore();
            sess.remember(question, rewritten, a.text);
            return finish(a, started, tracer);
        }

        // 9) 抽取式生成
        tracer.mark("generate_start");
        MockModel.Generation gen = model.generate(rewritten, result.getHits());
        tracer.mark("generate");

        Answer a = new Answer();
        a.text = gen.text;
        a.citations.addAll(gen.citations);
        a.score = top.getScore();
        a.cost = gen.cost;
        a.rewritten = rewritten;
        a.roles.addAll(roles);
        for (Hit h : result.getHits()) a.hits.add(hitMap(h));
        sess.remember(question, rewritten, a.text);
        finish(a, started, tracer);
        cache.set(key, a); // 缓存的是已 finish 的不可变快照
        return a;
    }

    private static Map<String, Object> hitMap(Hit h) {
        return MiniJson.obj(
                "citation", h.citation(),
                "score", h.getScore(),
                "section", h.getChunk().getSection(),
                "signals", h.getSignals(),
                "text", h.getChunk().getText());
    }

    private static Answer ans(String text, boolean refused, String reason) {
        Answer a = new Answer();
        a.text = text;
        a.refused = refused;
        a.reason = reason;
        return a;
    }

    private static Answer finish(Answer a, long started, Tracer tracer) {
        return finish(a, started, tracer, false);
    }

    private static Answer finish(Answer a, long started, Tracer tracer, boolean keepTrace) {
        a.latencyMs = ms(started);
        if (!keepTrace || a.trace.isEmpty()) a.trace.putAll(tracer.getSpans());
        return a;
    }

    private static double ms(long started) {
        return Math.round((System.nanoTime() - started) / 10000.0) / 100.0;
    }

    private static String cacheKey(String q, Set<String> roles, String version) {
        List<String> r = new ArrayList<>(roles);
        Collections.sort(r);
        return version + "|" + String.join(",", r) + "|" + q.trim().toLowerCase();
    }

    private static boolean containsAny(String text, List<String> words) {
        for (String w : words) if (text.contains(w)) return true;
        return false;
    }

    /** 简易 TTL + LRU 缓存 */
    private static final class Cache {
        private final int capacity;
        private final long ttl;
        private final LinkedHashMap<String, long[]> meta = new LinkedHashMap<>(); // key -> [timestamp]
        private final Map<String, Answer> data = new ConcurrentHashMap<>();

        Cache(int capacity, long ttl) { this.capacity = capacity; this.ttl = ttl; }

        synchronized Answer get(String key) {
            long[] m = meta.get(key);
            long now = System.currentTimeMillis();
            if (m == null || now - m[0] > ttl) { meta.remove(key); data.remove(key); return null; }
            meta.remove(key); meta.put(key, m); // LRU：移到末尾
            return data.get(key);
        }

        synchronized void set(String key, Answer value) {
            meta.remove(key);
            meta.put(key, new long[]{System.currentTimeMillis()});
            data.put(key, value);
            while (meta.size() > capacity) {
                String eldest = meta.keySet().iterator().next();
                meta.remove(eldest); data.remove(eldest);
            }
        }

        synchronized void clear() { meta.clear(); data.clear(); }
    }
}
