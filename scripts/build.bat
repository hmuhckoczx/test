@echo off
chcp 65001 >nul
setlocal

REM ===== 校园知识库问答系统 · 一键编译脚本 =====
REM 用法：双击运行，或命令行执行 scripts\build.bat
REM 依赖：JDK（javac）+ Tomcat 10 自带的 servlet-api.jar

set "CATALINA_HOME=D:\apache-tomcat-10.1.60-windows-x64\apache-tomcat-10.1.60"
set "SERVLET_API=%CATALINA_HOME%\lib\servlet-api.jar"
set "SRC=%~dp0..\src\main\java"
set "OUT=%~dp0..\src\main\webapp\WEB-INF\classes"
set "CORPUS=%~dp0..\src\main\resources\corpus\campus_docs.json"

echo [1/4] 检查环境
where javac >nul 2>&1
if errorlevel 1 (echo 错误：未找到 javac，请确认 JDK 已加入 PATH & exit /b 1)
if not exist "%SERVLET_API%" (echo 错误：找不到 servlet-api.jar，请修改 CATALINA_HOME & exit /b 1)

echo [2/4] 创建输出目录
if not exist "%OUT%" mkdir "%OUT%"

echo [3/4] 编译 Java 源码
dir /s /b "%SRC%\*.java" > "%TEMP%\ckqa_sources.txt"
javac -encoding UTF-8 -cp "%SERVLET_API%" -d "%OUT%" @"%TEMP%\ckqa_sources.txt"
if errorlevel 1 (echo 编译失败 & exit /b 1)

echo [4/4] 同步语料到 WEB-INF/classes
copy /Y "%CORPUS%" "%OUT%\corpus\campus_docs.json" >nul 2>&1
if not exist "%OUT%\corpus" mkdir "%OUT%\corpus"
copy /Y "%CORPUS%" "%OUT%\corpus\campus_docs.json" >nul

echo.
echo 编译完成！class 输出目录：%OUT%
echo 接下来：把 src\main\webapp 整个目录复制到 Tomcat\webapps 下，重命名为 campus-qa
echo         然后启动 Tomcat，浏览器访问 http://localhost:8080/campus-qa/
endlocal
