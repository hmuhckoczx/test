package edu.campus.qa.knowledge;

import edu.campus.qa.common.MiniJson;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 语料入库：切分、元数据注入。知识层只负责「把文档变成带元数据的片段」，不做检索。
 * 切分参数 180 字 / 40 字重叠：一条制度通常 100~300 字，切太碎丢前提，切太整引用失效。
 */
public final class Ingest {
    private static final int CHUNK_SIZE = 180;
    private static final int CHUNK_OVERLAP = 40;
    private Ingest() {}

    /** 从 campus_docs.json 的文本构建片段列表 */
    public static List<Chunk> loadCorpus(String json) {
        Object parsed = MiniJson.parse(json);
        if (!(parsed instanceof List)) throw new IllegalArgumentException("语料顶层必须是数组");
        List<Chunk> chunks = new ArrayList<>();
        for (Object raw : (List<?>) parsed) {
            chunks.addAll(splitDocument(asMap(raw)));
        }
        return chunks;
    }

    private static List<Chunk> splitDocument(Map<String, Object> raw) {
        String docId = str(raw, "doc_id", "");
        String title = str(raw, "title", "");
        String dept = str(raw, "dept", "");
        List<String> roles = strList(raw.get("roles"));
        if (roles.isEmpty()) roles = Arrays.asList("student", "teacher", "staff");
        String from = str(raw, "effective_from", "1970-01-01");
        String to = str(raw, "effective_to", "9999-12-31");
        String updated = str(raw, "updated_at", "");

        List<Chunk> chunks = new ArrayList<>();
        Object sectionsObj = raw.get("sections");
        if (!(sectionsObj instanceof List)) return chunks;
        int idx = 0;
        for (Object s : (List<?>) sectionsObj) {
            Map<String, Object> sm = asMap(s);
            String section = str(sm, "section", "");
            String body = str(sm, "text", "");
            int part = 0;
            for (String piece : windows(body)) {
                String chunkId = docId + "#" + idx + "." + part;
                chunks.add(new Chunk(chunkId, docId, title, dept, section, piece, roles, from, to, updated));
                part++;
            }
            idx++;
        }
        return chunks;
    }

    /** 按 CHUNK_SIZE 滑窗切分，尽量在句号处收口 */
    private static List<String> windows(String text) {
        text = text == null ? "" : text.trim();
        List<String> out = new ArrayList<>();
        if (text.isEmpty()) return out;
        if (text.length() <= CHUNK_SIZE) { out.add(text); return out; }
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(start + CHUNK_SIZE, text.length());
            if (end < text.length()) {
                for (char mark : new char[]{'。', '；', '！', '？', '\n'}) {
                    int lower = Math.min(start + CHUNK_SIZE / 2, end - 1);
                    int pos = text.lastIndexOf(mark, end - 1);
                    if (pos >= lower) { end = pos + 1; break; }
                }
            }
            String piece = text.substring(start, end).trim();
            if (!piece.isEmpty()) out.add(piece);
            if (end >= text.length()) break;
            start = Math.max(end - CHUNK_OVERLAP, start + 1);
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object o) {
        if (o instanceof Map) return (Map<String, Object>) o;
        return new LinkedHashMap<>();
    }

    private static String str(Map<String, Object> m, String key, String def) {
        Object v = m.get(key);
        return v == null ? def : String.valueOf(v);
    }

    @SuppressWarnings("unchecked")
    private static List<String> strList(Object v) {
        if (!(v instanceof List)) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        for (Object o : (List<?>) v) out.add(String.valueOf(o));
        return out;
    }
}
