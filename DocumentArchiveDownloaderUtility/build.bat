@echo off
setlocal

rem ================================================================
rem  Document Archive Downloader - Build Jar
rem
rem  Use this only when Java source code changes.
rem  Normal batch execution should use run-download.bat.
rem ================================================================

set "APP_HOME=%~dp0"
pushd "%APP_HOME%"

set "SRC_DIR=src"
set "BIN_DIR=bin"
set "BUILD_DIR=build"
set "DIST_DIR=dist"
set "SOURCES_FILE=%BUILD_DIR%\sources.txt"
set "MANIFEST_FILE=%BUILD_DIR%\MANIFEST.MF"
set "JAR_FILE=%DIST_DIR%\DocumentArchiveDownloaderUtility.jar"
set "MAIN_CLASS=com.mcgowan.utilities.documentarchive.DocumentArchiveDownloader"

set "JAVAC_EXE=javac"
set "JAR_EXE=jar"
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\javac.exe" set "JAVAC_EXE=%JAVA_HOME%\bin\javac.exe"
    if exist "%JAVA_HOME%\bin\jar.exe" set "JAR_EXE=%JAVA_HOME%\bin\jar.exe"
)

echo.
echo Building DocumentArchiveDownloaderUtility
echo App folder: %CD%
echo Java compiler: %JAVAC_EXE%
echo Jar tool: %JAR_EXE%
echo.

if not exist "%SRC_DIR%" (
    echo ERROR: Source folder not found: %SRC_DIR%
    popd
    exit /b 1
)

if exist "%BIN_DIR%" rmdir /s /q "%BIN_DIR%"
if exist "%BUILD_DIR%" rmdir /s /q "%BUILD_DIR%"
if not exist "%BIN_DIR%" mkdir "%BIN_DIR%"
if not exist "%BUILD_DIR%" mkdir "%BUILD_DIR%"
if not exist "%DIST_DIR%" mkdir "%DIST_DIR%"

dir /s /b "%SRC_DIR%\*.java" > "%SOURCES_FILE%"

"%JAVAC_EXE%" -source 1.8 -target 1.8 -cp "lib\*" -d "%BIN_DIR%" @"%SOURCES_FILE%"
if errorlevel 1 (
    echo ERROR: Java compile failed.
    popd
    exit /b 2
)

(
    echo Manifest-Version: 1.0
    echo Main-Class: %MAIN_CLASS%
    echo Class-Path: ../lib/jtds-1.2.2.jar
    echo.
) > "%MANIFEST_FILE%"

"%JAR_EXE%" cfm "%JAR_FILE%" "%MANIFEST_FILE%" -C "%BIN_DIR%" .
if errorlevel 1 (
    echo ERROR: Jar export failed.
    popd
    exit /b 3
)

echo Build completed successfully.
echo Jar file: %CD%\%JAR_FILE%
popd
exit /b 0
