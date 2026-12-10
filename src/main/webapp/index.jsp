<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>校园知识库问答系统 · 软件体系架构实验</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/css/style.css">
</head>
<body>
<div class="app">
    <header class="topbar">
        <div class="brand">
            <div class="logo">校</div>
            <div>
                <h1>校园知识库问答系统</h1>
                <p>Campus Knowledge-base QA · 软件体系架构课程实验</p>
            </div>
        </div>
        <div class="status" id="status">
            <span class="dot"></span><span id="statusText">知识库加载中…</span>
        </div>
    </header>

    <div class="layout">
        <!-- 左侧：架构与说明 -->
        <aside class="side">
            <section class="card">
                <h2>身份角色</h2>
                <p class="hint">切换角色体验权限过滤：不同身份可见的制度不同</p>
                <div class="roles" id="roles">
                    <button class="role active" data-role="student">🎓 学生</button>
                    <button class="role" data-role="teacher">👨‍🏫 教师</button>
                    <button class="role" data-role="staff">👔 职工</button>
                </div>
            </section>

            <section class="card">
                <h2>知识库概览</h2>
                <div class="stats" id="stats">读取中…</div>
            </section>

            <section class="card">
                <h2>试试这些提问</h2>
                <div class="examples" id="examples">
                    <button class="example">转专业需要什么条件？</button>
                    <button class="example">毕业需要多少学分？绩点要求多少？</button>
                    <button class="example">本科生最多能借几本书？借期多久？</button>
                    <button class="example">重修怎么收费？</button>
                    <button class="example">校园网一个账号能几台设备同时在线？</button>
                    <button class="example">教职工工资什么时候发？</button>
                </div>
            </section>

            <section class="card arch">
                <h2>处理链路</h2>
                <ol>
                    <li>输入门禁 · 注入拦截</li>
                    <li>查询改写 · 多轮指代</li>
                    <li>双路召回 · BM25 + 向量</li>
                    <li>RRF 融合 · 角色/时效过滤</li>
                    <li>重排 · 置信度判定</li>
                    <li>抽取式生成 · PII 脱敏</li>
                </ol>
                <p class="hint">点击答案下方的「检索详情」查看每一路的得分信号。</p>
            </section>
        </aside>

        <!-- 右侧：问答主区 -->
        <main class="main">
            <div class="chat" id="chat">
                <div class="welcome">
                    <div class="welcome-icon">💬</div>
                    <h2>有什么校园事务想了解？</h2>
                    <p>基于 13 份校园制度文档，只用证据回答，找不到依据时会明确拒答。</p>
                </div>
            </div>

            <div class="composer">
                <input type="text" id="question" placeholder="输入你的问题，例如：转专业需要什么条件？" autocomplete="off">
                <button id="sendBtn">发送</button>
                <button id="clearBtn" class="ghost" title="清空当前会话">新会话</button>
            </div>
            <div class="footnote">回车发送 · 多轮对话会自动补全指代（如接着问“那研究生呢？”）</div>
        </main>
    </div>
</div>

<script>
(function () {
    var ctx = '${pageContext.request.contextPath}';
    var sessionId = localStorage.getItem('ckqa_sid');
    if (!sessionId) {
        sessionId = 'web-' + Date.now() + '-' + Math.random().toString(36).slice(2, 8);
        localStorage.setItem('ckqa_sid', sessionId);
    }
    var role = 'student';
    var busy = false;

    function el(tag, cls, text) {
        var e = document.createElement(tag);
        if (cls) e.className = cls;
        if (text != null) e.textContent = text;
        return e;
    }

    function fmt(n) { return (Math.round(n * 100) / 100).toString(); }

    // 加载统计
    fetch(ctx + '/api/stats').then(function (r) { return r.json(); }).then(function (d) {
        if (d.ok) {
            var s = d.stats;
            document.getElementById('stats').innerHTML =
                '<div><span>制度文档</span><b>' + s.documents + '</b></div>' +
                '<div><span>知识片段</span><b>' + s.chunks + '</b></div>' +
                '<div><span>索引词项</span><b>' + s.terms + '</b></div>' +
                '<div><span>索引版本</span><b>' + s.version + '</b></div>';
            document.getElementById('statusText').textContent = '知识库就绪 · ' + s.version;
        }
    }).catch(function () {
        document.getElementById('statusText').textContent = '知识库状态未知';
    });

    // 角色切换
    document.getElementById('roles').addEventListener('click', function (e) {
        var btn = e.target.closest('.role');
        if (!btn) return;
        document.querySelectorAll('.role').forEach(function (b) { b.classList.remove('active'); });
        btn.classList.add('active');
        role = btn.dataset.role;
    });

    // 示例问题
    document.getElementById('examples').addEventListener('click', function (e) {
        var btn = e.target.closest('.example');
        if (!btn) return;
        document.getElementById('question').value = btn.textContent;
        ask();
    });

    function bubble(text, who) {
        var wrap = el('div', 'msg ' + who);
        var bubbleEl = el('div', 'bubble');
        bubbleEl.textContent = text;
        wrap.appendChild(bubbleEl);
        return wrap;
    }

    function ask() {
        if (busy) return;
        var input = document.getElementById('question');
        var q = input.value.trim();
        if (!q) return;
        busy = true;
        document.getElementById('sendBtn').disabled = true;

        var chat = document.getElementById('chat');
        var welcome = chat.querySelector('.welcome');
        if (welcome) welcome.remove();
        chat.appendChild(bubble(q, 'user'));

        var pending = bubble('检索中…', 'bot pending');
        chat.appendChild(pending);
        chat.scrollTop = chat.scrollHeight;

        fetch(ctx + '/api/ask', {
            method: 'POST',
            headers: {'Content-Type': 'application/json;charset=UTF-8'},
            body: JSON.stringify({question: q, role: role, session_id: sessionId})
        }).then(function (r) { return r.json(); }).then(function (d) {
            pending.remove();
            if (!d.ok) { chat.appendChild(bubble('请求失败：' + d.error, 'bot error')); return; }
            renderAnswer(chat, d.answer);
            input.value = '';
        }).catch(function (err) {
            pending.remove();
            chat.appendChild(bubble('网络错误：' + err, 'bot error'));
        }).finally(function () {
            busy = false;
            document.getElementById('sendBtn').disabled = false;
            input.focus();
        });
    }

    function renderAnswer(chat, a) {
        var wrap = el('div', 'msg bot');
        var box = el('div', 'answer');

        var meta = el('div', 'meta');
        var tag = el('span', 'tag' + (a.refused ? ' refused' : ' ok'), a.refused ? '拒答' : '已回答');
        meta.appendChild(tag);
        meta.appendChild(el('span', 'meta-item', '得分 ' + fmt(a.score)));
        meta.appendChild(el('span', 'meta-item', '耗时 ' + fmt(a.latency_ms) + ' ms'));
        if (a.cache_hit) meta.appendChild(el('span', 'meta-item cache', '缓存命中'));
        if (a.reason) meta.appendChild(el('span', 'meta-item reason', '原因：' + a.reason));
        box.appendChild(meta);

        box.appendChild(el('div', 'answer-text', a.text));

        if (a.rewritten && a.rewritten !== a.text) {
            box.appendChild(el('div', 'rewritten', '改写后查询：' + a.rewritten));
        }

        if (a.hits && a.hits.length) {
            var details = el('details', 'details');
            var summary = el('summary', null, '检索详情 · ' + a.hits.length + ' 条命中');
            details.appendChild(summary);
            a.hits.forEach(function (h, i) {
                var item = el('div', 'hit');
                item.appendChild(el('div', 'hit-title', '[' + (i + 1) + '] ' + h.citation + '  ·  score=' + fmt(h.score)));
                var sig = h.signals || {};
                item.appendChild(el('div', 'hit-sig',
                    'RRF=' + fmt(sig.rrf) + '  覆盖率=' + fmt(sig.coverage) +
                    '  置信=' + fmt(sig.confidence) + '  标题命中=' + fmt(sig.title) +
                    '  类型匹配=' + fmt(sig.type_fit)));
                item.appendChild(el('div', 'hit-text', h.text));
                details.appendChild(item);
            });
            box.appendChild(details);
        }

        var trace = a.trace || {};
        var keys = Object.keys(trace);
        if (keys.length) {
            box.appendChild(el('div', 'trace', '链路计时：' + keys.map(function (k) {
                return k + ' ' + fmt(trace[k]) + 'ms';
            }).join('  ·  ')));
        }

        wrap.appendChild(box);
        chat.appendChild(wrap);
        chat.scrollTop = chat.scrollHeight;
    }

    document.getElementById('sendBtn').addEventListener('click', ask);
    document.getElementById('question').addEventListener('keydown', function (e) {
        if (e.key === 'Enter') ask();
    });
    document.getElementById('clearBtn').addEventListener('click', function () {
        fetch(ctx + '/api/reset', {
            method: 'POST', headers: {'Content-Type': 'application/json;charset=UTF-8'},
            body: JSON.stringify({session_id: sessionId})
        }).then(function () {
            document.getElementById('chat').innerHTML =
                '<div class="welcome"><div class="welcome-icon">💬</div>' +
                '<h2>已开启新会话</h2><p>上下文已清空，可以开始新的提问。</p></div>';
        });
    });
})();
</script>
</body>
</html>
