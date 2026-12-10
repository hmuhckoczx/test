package edu.campus.qa.retrieve;

import edu.campus.qa.knowledge.Chunk;

import java.util.Map;

/** 一条命中结果：片段 + 最终得分 + 各路信号（便于实验分析） */
public final class Hit {
    private final Chunk chunk;
    private final double score;
    private final Map<String, Double> signals;

    public Hit(Chunk chunk, double score, Map<String, Double> signals) {
        this.chunk = chunk;
        this.score = score;
        this.signals = signals;
    }

    public Chunk getChunk() { return chunk; }
    public double getScore() { return score; }
    public Map<String, Double> getSignals() { return signals; }
    public String citation() { return chunk.citation(); }
    public double signal(String key) { return signals.getOrDefault(key, 0.0); }
}
