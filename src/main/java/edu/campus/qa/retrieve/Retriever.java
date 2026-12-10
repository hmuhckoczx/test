package edu.campus.qa.retrieve;

import edu.campus.qa.knowledge.Chunk;
import edu.campus.qa.text.TextUtil;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 检索编排：双路召回 → RRF 融合 → 业务过滤（角色/生效期）→ 重排与置信度。
 * 过滤放在重排之前：过滤是硬约束，不该看的片段一条都不能进候选。
 */
public final class Retriever {
    private static final int RRF_K = 60;
    private static final int RECALL_K = 20;
    private static final int DEFAULT_TOP_K = 5;
    private static final Pattern QUANTITY_CUE =
            Pattern.compile("多少|几[本册天次个]|多久|多长时间|什么时候|截止|标准|金额");
    private static final Pattern DIGIT = Pattern.compile("\\d");

    private final Index index;

    public Retriever(Index index) {
        this.index = index;
    }

    public SearchResult search(String query, Set<String> roles, LocalDate today, int topK, String confidenceQuery) {
        if (roles == null || roles.isEmpty()) roles = Collections.singleton("student");
        if (today == null) today = LocalDate.now();
        if (confidenceQuery == null) confidenceQuery = query;

        List<float[]> lexical = index.bm25(query, RECALL_K, true);
        List<float[]> semantic = index.vectorSearch(query, RECALL_K);
        List<float[]> fused = rrf(lexical, semantic);

        List<float[]> allowed = new ArrayList<>();
        double blockedTop = 0.0;
        int filtered = 0;
        for (float[] item : fused) {
            int docIndex = (int) item[0];
            double fusedScore = item[1];
            Chunk chunk = index.getChunks().get(docIndex);
            String verdict = check(chunk, roles, today);
            if ("ok".equals(verdict)) {
                allowed.add(new float[]{docIndex, (float) fusedScore});
            } else {
                filtered++;
                if ("acl".equals(verdict)) blockedTop = Math.max(blockedTop, fusedScore);
            }
        }

        List<Hit> hits = rerank(confidenceQuery, allowed, topK);
        double bm25Top = lexical.isEmpty() ? 0.0 : lexical.get(0)[1];
        return new SearchResult(hits, filtered, blockedTop, fused.size(), bm25Top);
    }

    public SearchResult search(String query, Set<String> roles) {
        return search(query, roles, LocalDate.now(), DEFAULT_TOP_K, query);
    }

    /** Reciprocal Rank Fusion：按名次融合两路召回 */
    private static List<float[]> rrf(List<float[]> a, List<float[]> b) {
        Map<Integer, Double> scores = new HashMap<>();
        for (List<float[]> ranking : new List[]{a, b}) {
            for (int rank = 0; rank < ranking.size(); rank++) {
                int doc = (int) ranking.get(rank)[0];
                scores.merge(doc, 1.0 / (RRF_K + rank + 1), Double::sum);
            }
        }
        List<Map.Entry<Integer, Double>> sorted = new ArrayList<>(scores.entrySet());
        sorted.sort((x, y) -> Double.compare(y.getValue(), x.getValue()));
        List<float[]> out = new ArrayList<>();
        for (Map.Entry<Integer, Double> e : sorted) out.add(new float[]{e.getKey(), e.getValue().floatValue()});
        return out;
    }

    /** 返回 ok / acl / expired，便于上层区分「没权限」与「已废止」 */
    private static String check(Chunk chunk, Set<String> roles, LocalDate today) {
        if (!chunk.getRoles().isEmpty()) {
            boolean hit = false;
            for (String r : chunk.getRoles()) if (roles.contains(r)) { hit = true; break; }
            if (!hit) return "acl";
        }
        try {
            LocalDate start = LocalDate.parse(chunk.getEffectiveFrom());
            LocalDate end = LocalDate.parse(chunk.getEffectiveTo());
            if (today.isBefore(start) || today.isAfter(end)) return "expired";
        } catch (DateTimeParseException ignored) {
            return "ok";
        }
        return "ok";
    }

    private List<Hit> rerank(String query, List<float[]> allowed, int topK) {
        if (allowed.isEmpty()) return Collections.emptyList();
        Set<String> terms = new HashSet<>(TextUtil.queryTerms(query));
        terms.addAll(TextUtil.expandTerms(query));

        double maxRrf = 0;
        for (float[] item : allowed) maxRrf = Math.max(maxRrf, item[1]);
        if (maxRrf == 0) maxRrf = 1.0;

        boolean quantity = QUANTITY_CUE.matcher(query).find();
        List<Hit> hits = new ArrayList<>();
        for (float[] item : allowed) {
            int docIndex = (int) item[0];
            double rrf = item[1];
            Chunk chunk = index.getChunks().get(docIndex);
            String body = chunk.getText() + chunk.getTitle() + chunk.getSection();
            Set<String> bodyTerms = TextUtil.queryTerms(body);
            Set<String> matched = new HashSet<>(terms);
            matched.retainAll(bodyTerms);

            double overlap = matched.size() / (double) Math.max(terms.size(), 1);
            double titleHit = intersects(terms, TextUtil.queryTerms(chunk.getTitle())) ? 1.0 : 0.0;
            double normRrf = rrf / maxRrf;
            double conf = idfCoverage(terms, matched);
            double typeFit = (quantity && DIGIT.matcher(chunk.getText()).find()) ? 1.0 : 0.4;
            double sectionHit = intersects(terms, TextUtil.queryTerms(chunk.getSection())) ? 1.0 : 0.0;
            double score = 0.40 * normRrf + 0.27 * overlap + 0.10 * titleHit + 0.13 * typeFit + 0.10 * sectionHit;

            Map<String, Double> signals = new LinkedHashMap<>();
            signals.put("rrf", round(normRrf, 4));
            signals.put("rrf_raw", round(rrf, 6));
            signals.put("coverage", round(overlap, 4));
            signals.put("title", titleHit);
            signals.put("confidence", round(conf, 4));
            signals.put("type_fit", typeFit);
            signals.put("section", sectionHit);
            hits.add(new Hit(chunk, round(score, 4), signals));
        }
        hits.sort((x, y) -> Double.compare(y.getScore(), x.getScore()));
        return hits.size() > topK ? new ArrayList<>(hits.subList(0, topK)) : hits;
    }

    /** 按 idf 加权的查询覆盖率：命中稀有词比命中「学校」更有说服力 */
    private double idfCoverage(Set<String> terms, Set<String> matched) {
        if (terms.isEmpty()) return 0.0;
        int n = index.size();
        double total = 0, covered = 0;
        for (String t : terms) {
            int[] pl = index.getPostings().get(t);
            int df = pl == null ? 0 : pl.length / 2;
            double idf = Math.log(1 + (n - df + 0.5) / (df + 0.5));
            total += idf;
            if (matched.contains(t)) covered += idf;
        }
        return total <= 0 ? 0.0 : covered / total;
    }

    private static boolean intersects(Set<String> a, Set<String> b) {
        for (String s : a) if (b.contains(s)) return true;
        return false;
    }

    private static double round(double v, int scale) {
        double p = Math.pow(10, scale);
        return Math.round(v * p) / p;
    }
}
