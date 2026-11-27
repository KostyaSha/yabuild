@echo off
setlocal DisableDelayedExpansion
set "YABUILD_JAVA=java.exe"
if defined JAVA_HOME set "YABUILD_JAVA=%JAVA_HOME%\bin\java.exe"
set "YABUILD_CP=%~dp0..\lib\*"
if defined YABUILD_CLASSPATH set "YABUILD_CP=%YABUILD_CP%;%YABUILD_CLASSPATH%"
"%YABUILD_JAVA%" -cp "%YABUILD_CP%" com.github.kostyasha.yabuild.commands.CLI %*
exit /b %ERRORLEVEL%
