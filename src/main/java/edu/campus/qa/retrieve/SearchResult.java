package edu.campus.qa.retrieve;

import java.util.List;

/** 检索结果：命中列表 + 诊断字段 */
public final class SearchResult {
    private final List<Hit> hits;
    private final int filtered;
    private final double blockedTop;
    private final int recall;
    private final double bm25Top;

    public SearchResult(List<Hit> hits, int filtered, double blockedTop, int recall, double bm25Top) {
        this.hits = hits;
        this.filtered = filtered;
        this.blockedTop = blockedTop;
        this.recall = recall;
        this.bm25Top = bm25Top;
    }

    public List<Hit> getHits() { return hits; }
    public int getFiltered() { return filtered; }
    public double getBlockedTop() { return blockedTop; }
    public int getRecall() { return recall; }
    public double getBm25Top() { return bm25Top; }

    /** 被权限/时效挡掉的候选排名高于可见候选 → 需要区分「没权限」与「没知识」 */
    public boolean isBlockedOut() {
        if (hits.isEmpty()) return blockedTop > 0;
        return blockedTop > hits.get(0).signal("rrf_raw");
    }
}
