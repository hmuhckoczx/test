package edu.campus.qa.service;

import edu.campus.qa.common.MiniJson;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 问答响应对象，同时提供 API 序列化 */
public final class Answer {
    String text = "";
    List<String> citations = new ArrayList<>();
    boolean refused;
    String reason = "";
    double score;
    boolean cacheHit;
    double latencyMs;
    double cost;
    Map<String, Double> trace = new LinkedHashMap<>();
    List<Map<String, Object>> hits = new ArrayList<>();
    String rewritten = "";
    Set<String> roles = new LinkedHashSet<>();

    public Map<String, Object> toMap() {
        return MiniJson.obj(
                "text", text,
                "citations", citations,
                "refused", refused,
                "reason", reason,
                "score", score,
                "cache_hit", cacheHit,
                "latency_ms", latencyMs,
                "cost", cost,
                "trace", trace,
                "hits", hits,
                "rewritten", rewritten,
                "roles", new ArrayList<>(roles));
    }

    // ---- getter（供 JSP / Servlet 读取）----
    public String getText() { return text; }
    public List<String> getCitations() { return citations; }
    public boolean isRefused() { return refused; }
    public String getReason() { return reason; }
    public double getScore() { return score; }
    public boolean isCacheHit() { return cacheHit; }
    public double getLatencyMs() { return latencyMs; }
    public double getCost() { return cost; }
    public Map<String, Double> getTrace() { return trace; }
    public String getRewritten() { return rewritten; }
}
