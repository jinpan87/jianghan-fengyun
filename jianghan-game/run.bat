@echo off
rem Build (skip tests) and launch the game. Double-click, or run from the jianghan-game folder.
cd /d "%~dp0"
call mvn -B -q package -DskipTests
if errorlevel 1 (
    echo Build failed.
    pause
    exit /b 1
)
java -Xmx3g -jar lwjgl3\target\jianghan-fengyun.jar
if errorlevel 1 pause
