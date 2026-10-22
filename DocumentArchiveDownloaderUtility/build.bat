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
set "DOWNLOAD_MANIFEST=%BUILD_DIR%\DOWNLOAD.MF"
set "ENCRYPT_MANIFEST=%BUILD_DIR%\ENCRYPT.MF"
set "DOWNLOAD_JAR=%DIST_DIR%\DocumentArchiveDownloader.jar"
set "ENCRYPT_JAR=%DIST_DIR%\DocumentPathEncryptor.jar"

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
    echo Main-Class: com.mcgowan.utilities.documentarchive.DocumentArchiveDownloader
    echo Class-Path: ../lib/jtds-1.2.2.jar
    echo.
) > "%DOWNLOAD_MANIFEST%"

"%JAR_EXE%" cfm "%DOWNLOAD_JAR%" "%DOWNLOAD_MANIFEST%" -C "%BIN_DIR%" .
if errorlevel 1 (
    echo ERROR: Downloader jar export failed.
    popd
    exit /b 3
)

(
    echo Manifest-Version: 1.0
    echo Main-Class: com.mcgowan.utilities.documentarchive.DocumentPathEncryptor
    echo Class-Path: ../lib/jtds-1.2.2.jar
    echo.
) > "%ENCRYPT_MANIFEST%"

"%JAR_EXE%" cfm "%ENCRYPT_JAR%" "%ENCRYPT_MANIFEST%" -C "%BIN_DIR%" .
if errorlevel 1 (
    echo ERROR: Path encryptor jar export failed.
    popd
    exit /b 4
)

echo Build completed successfully.
echo Downloader jar: %CD%\%DOWNLOAD_JAR%
echo Encryptor jar : %CD%\%ENCRYPT_JAR%
popd
exit /b 0
