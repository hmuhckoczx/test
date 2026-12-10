package edu.campus.qa.knowledge;

import java.util.Collections;
import java.util.List;

/** 带元数据的知识片段：检索与过滤的最小单位 */
public final class Chunk {
    private final String chunkId;
    private final String docId;
    private final String title;
    private final String dept;
    private final String section;
    private final String text;
    private final List<String> roles;
    private final String effectiveFrom;
    private final String effectiveTo;
    private final String updatedAt;

    public Chunk(String chunkId, String docId, String title, String dept, String section,
                 String text, List<String> roles, String effectiveFrom, String effectiveTo, String updatedAt) {
        this.chunkId = chunkId;
        this.docId = docId;
        this.title = title;
        this.dept = dept;
        this.section = section;
        this.text = text;
        this.roles = roles == null ? Collections.emptyList() : roles;
        this.effectiveFrom = effectiveFrom == null ? "1970-01-01" : effectiveFrom;
        this.effectiveTo = effectiveTo == null ? "9999-12-31" : effectiveTo;
        this.updatedAt = updatedAt == null ? "" : updatedAt;
    }

    public String getChunkId() { return chunkId; }
    public String getDocId() { return docId; }
    public String getTitle() { return title; }
    public String getDept() { return dept; }
    public String getSection() { return section; }
    public String getText() { return text; }
    public List<String> getRoles() { return roles; }
    public String getEffectiveFrom() { return effectiveFrom; }
    public String getEffectiveTo() { return effectiveTo; }
    public String getUpdatedAt() { return updatedAt; }

    public String citation() {
        return "《" + title + "》" + section;
    }
}
