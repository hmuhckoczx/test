package edu.campus.qa.access;

import edu.campus.qa.common.MiniJson;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** POST /api/reset  重置会话上下文 */
@WebServlet(name = "ResetServlet", urlPatterns = {"/api/reset"})
public class ResetServlet extends BaseServlet {
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        req.setCharacterEncoding("UTF-8");
        String body = new String(req.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        String sid = "";
        try {
            Object v = MiniJson.parseObject(body).get("session_id");
            if (v != null) sid = String.valueOf(v).trim();
        } catch (Exception ignored) { }
        if (sid.isEmpty()) sid = "anonymous";
        service().resetSession(sid);
        writeJson(resp, MiniJson.obj("ok", true, "session_id", sid, "message", "会话已重置"));
    }
}
