@echo off
setlocal
cd /d "%~dp0"

if not exist build\test-classes mkdir build\test-classes
dir /s /b src\*.java > build\test-sources.txt
dir /s /b test\*.java >> build\test-sources.txt
javac -source 1.8 -target 1.8 -cp "lib\*" -d build\test-classes @build\test-sources.txt
if errorlevel 1 exit /b 1

java -cp "build\test-classes;lib\*" com.mcgowan.utilities.documentarchive.DocumentArchiveDownloaderTest
