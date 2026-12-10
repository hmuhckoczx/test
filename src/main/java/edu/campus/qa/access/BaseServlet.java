package edu.campus.qa.access;

import edu.campus.qa.common.MiniJson;
import edu.campus.qa.service.QAService;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Servlet 基类：统一的 JSON 输出与共享服务获取 */
public abstract class BaseServlet extends HttpServlet {
    protected QAService service() {
        return (QAService) getServletContext().getAttribute(AppConfig.KEY);
    }

    protected void writeJson(HttpServletResponse resp, Map<String, Object> data) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        resp.setCharacterEncoding("UTF-8");
        resp.setHeader("Cache-Control", "no-store");
        PrintWriter out = resp.getWriter();
        out.write(MiniJson.stringify(data));
        out.flush();
    }

    protected void writeError(HttpServletResponse resp, int code, String msg) throws IOException {
        resp.setStatus(code);
        writeJson(resp, MiniJson.obj("ok", false, "error", msg));
    }
}
