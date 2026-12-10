package edu.campus.qa.access;

import edu.campus.qa.common.MiniJson;
import edu.campus.qa.service.Answer;
import edu.campus.qa.service.QAService;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** 问答入口：POST /api/ask  {question, role, session_id} */
@WebServlet(name = "AskServlet", urlPatterns = {"/api/ask"})
public class AskServlet extends BaseServlet {
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        req.setCharacterEncoding("UTF-8");
        String body = new String(req.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        String question, role, sessionId;
        try {
            Map<String, Object> json = MiniJson.parseObject(body);
            question = str(json.get("question"));
            role = str(json.get("role"));
            sessionId = str(json.get("session_id"));
        } catch (Exception ex) {
            writeError(resp, 400, "请求体不是合法 JSON");
            return;
        }
        if (question.isEmpty()) {
            writeError(resp, 400, "问题不能为空");
            return;
        }
        if (sessionId.isEmpty()) sessionId = "anonymous";
        if (role.isEmpty()) role = "student";

        Set<String> roles = new LinkedHashSet<>(Arrays.asList(role.split(",")));
        roles.removeIf(String::isEmpty);

        QAService svc = service();
        Answer answer = svc.ask(question, sessionId, roles);
        Map<String, Object> result = MiniJson.obj(
                "ok", true,
                "answer", answer.toMap(),
                "history_count", svc.sessionHistory(sessionId).size());
        writeJson(resp, result);
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }
}
