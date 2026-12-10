package edu.campus.qa.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 会话状态与查询改写。改写只做两件事：指代补全与口语归一。
 * 不让模型自由改写——改写一旦跑偏，检索再也回不来且不可回归测试。
 */
public final class Session {
    private static final List<String> COREFERENCE =
            Arrays.asList("那", "它", "这个", "那个", "还有", "另外", "同上");
    private static final Map<String, String> COLLOQUIAL = new LinkedHashMap<>();
    static {
        COLLOQUIAL.put("咋办", "怎么办");
        COLLOQUIAL.put("咋", "怎么");
        COLLOQUIAL.put("能不能", "是否可以");
        COLLOQUIAL.put("可不可以", "是否可以");
        COLLOQUIAL.put("啥", "什么");
        COLLOQUIAL.put("几号", "日期");
    }
    private static final DateTimeFormatter FMT = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    public static final class Turn {
        public final String question;
        public final String rewritten;
        public final String answer;
        public final String at;
        Turn(String question, String rewritten, String answer) {
            this.question = question;
            this.rewritten = rewritten;
            this.answer = answer;
            this.at = LocalDateTime.now().format(FMT);
        }
        public Map<String, Object> toMap() {
            return edu.campus.qa.common.MiniJson.obj(
                    "question", question, "rewritten", rewritten, "answer", answer, "at", at);
        }
    }

    private final String sessionId;
    private Set<String> roles;
    private final Deque<Turn> turns = new ArrayDeque<>();
    private final int maxTurns = 12;

    public Session(String sessionId, Set<String> roles) {
        this.sessionId = sessionId;
        this.roles = roles == null ? new HashSet<>(java.util.Collections.singleton("student")) : new HashSet<>(roles);
    }

    public String getSessionId() { return sessionId; }
    public Set<String> getRoles() { return roles; }
    public void setRoles(Set<String> roles) { this.roles = new HashSet<>(roles); }
    public List<Turn> getTurns() { return new ArrayList<>(turns); }

    public String rewrite(String question) {
        String q = question == null ? "" : question.trim();
        for (Map.Entry<String, String> e : COLLOQUIAL.entrySet()) q = q.replace(e.getKey(), e.getValue());
        if (!turns.isEmpty() && needsContext(q)) {
            Turn last = turns.peekLast();
            q = focus(last.rewritten) + " " + q;
        }
        return q.replaceAll("\\s+", " ").trim();
    }

    public void remember(String question, String rewritten, String answer) {
        turns.addLast(new Turn(question, rewritten, answer));
        while (turns.size() > maxTurns) turns.pollFirst();
    }

    private static boolean needsContext(String q) {
        if (q.length() <= 12) {
            for (String w : COREFERENCE) if (q.startsWith(w)) return true;
        }
        return q.contains("它") || q.contains("这个") || q.contains("那个");
    }

    /** 取上一轮问题里的实词主题，最多 4 段，避免整句拖入下一轮 */
    private static String focus(String text) {
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (String token : text.split("[\\s，。？?]+")) {
            if (token.length() > 1) {
                if (count > 0) sb.append(' ');
                sb.append(token);
                if (++count >= 4) break;
            }
        }
        return sb.toString();
    }
}
