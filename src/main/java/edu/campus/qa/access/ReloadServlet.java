package edu.campus.qa.access;

import edu.campus.qa.common.MiniJson;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** POST /api/reload  零停机热更新：提交新的制度语料 JSON 数组，重建索引并原子切换 */
@WebServlet(name = "ReloadServlet", urlPatterns = {"/api/reload"})
public class ReloadServlet extends BaseServlet {
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        req.setCharacterEncoding("UTF-8");
        String body = new String(req.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        try {
            String version = service().reload(body);
            Map<String, Object> stats = service().stats();
            writeJson(resp, MiniJson.obj("ok", true, "version", version, "stats", stats));
        } catch (Exception ex) {
            writeError(resp, 400, "语料格式错误: " + ex.getMessage());
        }
    }
}
