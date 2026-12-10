package edu.campus.qa.access;

import edu.campus.qa.common.MiniJson;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** GET /api/history?session_id=xxx  会话历史 */
@WebServlet(name = "HistoryServlet", urlPatterns = {"/api/history"})
public class HistoryServlet extends BaseServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String sid = req.getParameter("session_id");
        if (sid == null || sid.isEmpty()) sid = "anonymous";
        List<Map<String, Object>> history = service().sessionHistory(sid);
        writeJson(resp, MiniJson.obj("ok", true, "session_id", sid, "turns", history));
    }
}
