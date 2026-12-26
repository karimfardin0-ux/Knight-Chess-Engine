@echo off
setlocal
set "PROJECT_DIR=%~dp0"
set "JAVA_COMMAND=java.exe"
if defined JAVA_HOME set "JAVA_COMMAND=%JAVA_HOME:"=%\bin\java.exe"
"%JAVA_COMMAND%" "-Dorg.gradle.appname=gradlew" -classpath "%PROJECT_DIR%gradle\wrapper\gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain %*
exit /b %ERRORLEVEL%
