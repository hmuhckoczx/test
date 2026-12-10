package edu.campus.qa.access;

import edu.campus.qa.common.MiniJson;
import edu.campus.qa.service.QAService;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

import java.util.Map;

/** 应用启动时初始化唯一的 QAService 单例，放入 ServletContext 供所有 Servlet 共享 */
@WebListener
public class AppConfig implements ServletContextListener {
    public static final String KEY = "qaService";

    @Override
    public void contextInitialized(ServletContextEvent event) {
        QAService service = new QAService();
        event.getServletContext().setAttribute(KEY, service);
        Map<String, Object> stats = service.stats();
        System.out.println("[ckqa] 知识库就绪: " + MiniJson.stringify(stats));
    }
}
