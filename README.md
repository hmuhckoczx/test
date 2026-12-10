# 校园知识库问答系统 · JavaWeb 实验程序

《软件体系架构》课程实验程序。把 Python 原型（Code/campus-qa）完整迁移为 **Servlet + JSP** 的 JavaWeb 应用，零第三方依赖，可直接部署到 Tomcat。

![首页](docs/screenshot-home.png)

![问答结果](docs/screenshot-answer.png)

## 一、它验证了什么

这是一个"带架构约束的问答系统"，不是聊天机器人。运行它能直观看到课程里的架构决策落地：

| 架构关注点 | 在代码中的体现 |
|---|---|
| 分层架构 | `access → service → generate/retrieve → knowledge` 单向依赖，包即层 |
| 双路召回 + RRF | `retrieve/Index.java`（BM25 + 哈希向量）、`Retriever.java`（RRF 融合） |
| 质量属性驱动 | 角色/时效过滤在重排之前（硬约束先于软排序），`Retriever.check()` |
| 可替换生成层 | `generate/MockModel.java` 抽取式生成，接口可换成大模型 |
| 零停机更新 | `KnowledgeStore` 双缓冲快照 + volatile 原子换指针 |
| 降级与拒答 | `Guard` 注入拦截 + 置信度拒答，答错代价高于不答 |
| 横切关注点 | `EncodingFilter` 统一编码、`Tracer` 全链路计时、TTL+LRU 缓存 |

## 二、环境

- JDK 17（已在 `D:\jdk`）
- Tomcat 10.1.60（已在 `D:\apache-tomcat-10.1.60-windows-x64\apache-tomcat-10.1.60`）
- Tomcat 10 使用 `jakarta.servlet.*` 命名空间，本项目按此编写

## 三、部署运行（三种方式任选）

### 方式 A：直接部署 WAR（最快）

```bat
:: 1. 编译并打包
scripts\package.bat

:: 2. 把生成的 campus-qa.war 复制到 Tomcat\webapps\
:: 3. 启动 Tomcat\bin\startup.bat
:: 4. 浏览器打开 http://localhost:8080/campus-qa/
```

### 方式 B：目录部署

```bat
:: 1. 编译
scripts\build.bat

:: 2. 把 src\main\webapp 整个目录复制到 Tomcat\webapps\ 下，重命名为 campus-qa
:: 3. 启动 Tomcat，访问 http://localhost:8080/campus-qa/
```

### 方式 C：IDEA 中运行

1. File → New → Project from Existing Sources，选择本目录；
2. Project Structure → Modules → Sources，把 `src/main/java` 标为源码根，`src/main/resources` 标为资源根；
3. Project Structure → Libraries，添加 Tomcat 的 `lib/servlet-api.jar`；
4. 配置 Tomcat Server（Local），Deployment 里添加 `src/main/webapp`，Application context 设为 `/campus-qa`；
5. 运行，浏览器访问 `http://localhost:8080/campus-qa/`。

> 说明：本项目未用 Maven，就是为了离线可编译、可部署。若用 IDEA，按上面三步配置即可，无需下载任何依赖。

## 四、功能与接口

页面功能：角色切换（学生/教师/职工）、多轮问答、示例问题、命中片段与得分信号可视化、链路计时、新会话重置。

内部 JSON API：

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/ask` | 问答：`{question, role, session_id}` |
| GET | `/api/stats` | 索引规模与版本 |
| GET | `/api/history?session_id=` | 会话历史 |
| POST | `/api/reset` | 重置会话：`{session_id}` |
| POST | `/api/reload` | 零停机热更新语料：`{语料JSON数组}` |

curl 示例：

```bash
curl -X POST http://localhost:8080/campus-qa/api/ask \
  -H "Content-Type: application/json" \
  -d '{"question":"转专业需要什么条件？","role":"student","session_id":"test"}'
```

## 五、目录结构

```
campus-qa-web/
├─ src/main/java/edu/campus/qa/
│  ├─ access/    接入层：Servlet 与过滤器（Ask/Stats/History/Reset/Reload）
│  ├─ service/   编排层：QAService 主链路、Session 多轮、Tracer 计时
│  ├─ retrieve/  检索层：Index（BM25+向量）、Retriever（RRF+过滤+重排）
│  ├─ generate/  生成层：MockModel 抽取式生成、Guard 门禁
│  ├─ knowledge/ 知识层：Ingest 切分、KnowledgeStore 原子换索引
│  ├─ text/      文本层：NFKC 归一化、单字+二元组分词、同义扩展
│  └─ common/    公共：MiniJson 零依赖 JSON 解析/序列化
├─ src/main/resources/corpus/campus_docs.json   13 份校园制度
├─ src/main/webapp/       JSP + CSS + WEB-INF/web.xml
├─ scripts/               build.bat / package.bat / SmokeTest.java
└─ campus-qa.war          打包产物（package.bat 生成）
```
