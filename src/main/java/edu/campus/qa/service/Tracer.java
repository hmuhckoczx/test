package edu.campus.qa.service;

import java.util.LinkedHashMap;
import java.util.Map;

/** 全链路计时：记录各阶段耗时，便于实验观测编排开销 */
public final class Tracer {
    private final Map<String, Double> spans = new LinkedHashMap<>();
    private long last = System.nanoTime();

    public void mark(String name) {
        long now = System.nanoTime();
        spans.put(name, Math.round((now - last) / 10000.0) / 100.0); // 毫秒，保留 2 位
        last = now;
    }

    public Map<String, Double> getSpans() {
        return new LinkedHashMap<>(spans);
    }
}
