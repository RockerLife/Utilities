@echo off
setlocal
cd /d "%~dp0"

if not exist build\test-classes mkdir build\test-classes
dir /s /b src\*.java > build\test-sources.txt
dir /s /b client-src\*.java >> build\test-sources.txt
dir /s /b migration-src\*.java >> build\test-sources.txt
dir /s /b test\*.java >> build\test-sources.txt
javac -source 1.8 -target 1.8 -Xlint:none -d build\test-classes @build\test-sources.txt
if errorlevel 1 exit /b 1

java -cp "build\test-classes;lib\*" com.protexure.storage.SecureDocumentPathUtilTest
