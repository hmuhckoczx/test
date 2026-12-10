package edu.campus.qa.access;

import edu.campus.qa.common.MiniJson;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.Map;

/** GET /api/stats  索引规模与健康状态 */
@WebServlet(name = "StatsServlet", urlPatterns = {"/api/stats"})
public class StatsServlet extends BaseServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> data = MiniJson.obj("ok", true, "stats", service().stats());
        writeJson(resp, data);
    }
}
