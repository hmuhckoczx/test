package edu.campus.qa.knowledge;

import edu.campus.qa.retrieve.Index;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 知识库存储：索引快照 + 原子替换（双缓冲）。
 * 入库构建全新快照，再用一次 volatile 赋值完成切换；读侧无锁，要么读全旧要么读全新。
 */
public final class KnowledgeStore {
    private final AtomicInteger generation = new AtomicInteger(0);
    private volatile Index index = Index.build(java.util.Collections.emptyList(), "empty");

    /** 从 classpath 读取语料并重建索引；返回新版本号 */
    public synchronized String reload(String resourcePath) {
        String json = readResource(resourcePath);
        List<Chunk> chunks = Ingest.loadCorpus(json);
        return swap(chunks);
    }

    /** 用外部 payload 重建（供管理接口热更新） */
    public synchronized String reloadFromPayload(String json) {
        return swap(Ingest.loadCorpus(json));
    }

    private String swap(List<Chunk> chunks) {
        int g = generation.incrementAndGet();
        Index newIndex = Index.build(chunks, "v" + g);
        index = newIndex; // 单次 volatile 写入，原子切换
        return newIndex.getVersion();
    }

    public Index getIndex() { return index; }
    public String getVersion() { return index.getVersion(); }

    public Map<String, Object> stats() {
        return edu.campus.qa.common.MiniJson.obj(
                "documents", index.docCount(),
                "chunks", index.size(),
                "terms", index.termCount(),
                "version", index.getVersion());
    }

    private static String readResource(String path) {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("找不到语料资源: " + path);
            return new String(readAll(in), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("读取语料失败: " + path, e);
        }
    }

    private static byte[] readAll(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        return out.toByteArray();
    }
}
