@echo off
chcp 65001 >nul
setlocal

REM ===== 打包为可直接部署的 WAR =====
REM 先调用 build.bat 编译，再用 JDK 自带 jar 命令打成 campus-qa.war

call "%~dp0build.bat"
if errorlevel 1 exit /b 1

set "WEBAPP=%~dp0..\src\main\webapp"
set "WAR=%~dp0..\campus-qa.war"

echo 正在打包 %WAR% ...
if exist "%WAR%" del "%WAR%"
pushd "%WEBAPP%"
jar -cf "%WAR%" .
popd
if errorlevel 1 (echo 打包失败 & exit /b 1)

echo 打包完成：%WAR%
echo 把 campus-qa.war 复制到 Tomcat\webapps 下，启动 Tomcat 即自动解压部署。
endlocal
