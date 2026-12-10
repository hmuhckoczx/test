package edu.campus.qa.retrieve;

import edu.campus.qa.knowledge.Chunk;
import edu.campus.qa.text.TextUtil;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 检索结构：BM25 倒排 + 哈希向量。构建完成后只读，
 * 更新由 KnowledgeStore 用「新老快照 + 原子换指针」完成，检索线程读不到半成品。
 */
public final class Index {
    private static final double K1 = 1.2;
    private static final double B = 0.75;
    private static final int VECTOR_DIM = 512;

    private final List<Chunk> chunks;
    private final Map<String, int[]> postings;   // term -> [docIndex, tf, docIndex, tf ...]
    private final int[] lengths;
    private final double avgLen;
    private final List<Map<Integer, Double>> vectors;
    private final double[] norms;
    private final String version;

    private Index(List<Chunk> chunks, Map<String, int[]> postings, int[] lengths, double avgLen,
                  List<Map<Integer, Double>> vectors, double[] norms, String version) {
        this.chunks = chunks;
        this.postings = postings;
        this.lengths = lengths;
        this.avgLen = avgLen;
        this.vectors = vectors;
        this.norms = norms;
        this.version = version;
    }

    public static Index build(List<Chunk> input, String version) {
        List<Chunk> chunks = new ArrayList<>(input);
        Map<String, List<int[]>> tmp = new HashMap<>();
        int[] lengths = new int[chunks.size()];
        List<Map<Integer, Double>> vectors = new ArrayList<>();
        double[] norms = new double[chunks.size()];
        long totalLen = 0;

        for (int i = 0; i < chunks.size(); i++) {
            Chunk c = chunks.get(i);
            List<String> tokens = TextUtil.tokenize(c.getText() + " " + c.getTitle() + " " + c.getSection());
            lengths[i] = tokens.size();
            totalLen += tokens.size();
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (String t : tokens) counts.merge(t, 1, Integer::sum);
            for (Map.Entry<String, Integer> e : counts.entrySet()) {
                tmp.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(new int[]{i, e.getValue()});
            }
            Map<Integer, Double> vec = hashVector(counts);
            vectors.add(vec);
            norms[i] = norm(vec);
        }

        Map<String, int[]> postings = new HashMap<>();
        for (Map.Entry<String, List<int[]>> e : tmp.entrySet()) {
            List<int[]> pl = e.getValue();
            int[] arr = new int[pl.size() * 2];
            for (int i = 0; i < pl.size(); i++) {
                arr[i * 2] = pl.get(i)[0];
                arr[i * 2 + 1] = pl.get(i)[1];
            }
            postings.put(e.getKey(), arr);
        }
        double avg = chunks.isEmpty() ? 0 : (double) totalLen / chunks.size();
        return new Index(chunks, postings, lengths, avg, vectors, norms, version);
    }

    /** 词法检索 BM25，返回 [片段下标, 得分] */
    public List<float[]> bm25(String query, int topK, boolean expand) {
        List<String> terms = new ArrayList<>(TextUtil.tokenize(query));
        if (expand) {
            for (String t : TextUtil.expandTerms(query)) terms.add(t.toLowerCase());
        }
        List<float[]> result = new ArrayList<>();
        if (terms.isEmpty() || chunks.isEmpty()) return result;

        int n = chunks.size();
        Map<Integer, Double> scores = new HashMap<>();
        for (String term : new java.util.HashSet<>(terms)) {
            int[] pl = postings.get(term);
            if (pl == null) continue;
            int df = pl.length / 2;
            double idf = Math.log(1 + (n - df + 0.5) / (df + 0.5));
            for (int i = 0; i < pl.length; i += 2) {
                int doc = pl[i], tf = pl[i + 1];
                double denom = tf + K1 * (1 - B + B * lengths[doc] / Math.max(avgLen, 1e-9));
                scores.merge(doc, idf * tf * (K1 + 1) / denom, Double::sum);
            }
        }
        List<Map.Entry<Integer, Double>> sorted = new ArrayList<>(scores.entrySet());
        sorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        int limit = Math.min(topK, sorted.size());
        for (int i = 0; i < limit; i++) {
            result.add(new float[]{sorted.get(i).getKey(), sorted.get(i).getValue().floatValue()});
        }
        return result;
    }

    /** 向量检索：哈希向量余弦相似度（embedding 的可替换占位） */
    public List<float[]> vectorSearch(String query, int topK) {
        List<String> tokens = TextUtil.tokenize(query);
        if (tokens.isEmpty()) return Collections.emptyList();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String t : tokens) counts.merge(t, 1, Integer::sum);
        Map<Integer, Double> qv = hashVector(counts);
        double qn = norm(qv);
        if (qn == 0) return Collections.emptyList();

        List<float[]> scored = new ArrayList<>();
        for (int i = 0; i < vectors.size(); i++) {
            double ni = norms[i];
            if (ni == 0) continue;
            double dot = 0;
            for (Map.Entry<Integer, Double> e : qv.entrySet()) {
                Double w = vectors.get(i).get(e.getKey());
                if (w != null) dot += e.getValue() * w;
            }
            double cos = dot / (qn * ni);
            if (cos > 0) scored.add(new float[]{i, (float) cos});
        }
        scored.sort((a, b) -> Float.compare(b[1], a[1]));
        return scored.size() > topK ? new ArrayList<>(scored.subList(0, topK)) : scored;
    }

    private static Map<Integer, Double> hashVector(Map<String, Integer> counts) {
        Map<Integer, Double> vec = new HashMap<>();
        try {
            MessageDigest md5 = MessageDigest.getInstance("MD5");
            for (Map.Entry<String, Integer> e : counts.entrySet()) {
                byte[] digest = md5.digest(e.getKey().getBytes("UTF-8"));
                int dim = ((digest[0] & 0xFF) << 24 | (digest[1] & 0xFF) << 16
                        | (digest[2] & 0xFF) << 8 | (digest[3] & 0xFF)) & 0x7FFFFFFF;
                dim %= VECTOR_DIM;
                double sign = (digest[4] & 1) == 0 ? 1.0 : -1.0;
                vec.merge(dim, sign * (1 + Math.log(e.getValue())), Double::sum);
            }
        } catch (Exception ex) {
            throw new IllegalStateException("MD5 不可用", ex);
        }
        return vec;
    }

    private static double norm(Map<Integer, Double> vec) {
        double s = 0;
        for (double v : vec.values()) s += v * v;
        return Math.sqrt(s);
    }

    public List<Chunk> getChunks() { return chunks; }
    public Map<String, int[]> getPostings() { return postings; }
    public String getVersion() { return version; }
    public int size() { return chunks.size(); }
    public int termCount() { return postings.size(); }
    public int docCount() {
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (Chunk c : chunks) ids.add(c.getDocId());
        return ids.size();
    }
}
