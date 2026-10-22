@echo off
setlocal

rem ================================================================
rem  Document Archive Downloader
rem
rem  How to use:
rem    1. Keep this file in the project folder.
rem    2. Select a downloader config and source table.
rem    3. Double-click this file, or schedule this file in Task Scheduler.
rem
rem  This batch file is location independent.
rem  It always runs from the folder where this .bat file exists.
rem ================================================================

rem ---------- Simple Settings ----------
set "CONFIG_FILE=config\document-downloader.properties"
set "APP_JAR=dist\DocumentArchiveDownloader.jar"
set "LIB_FOLDER=lib"
set "LOG_FOLDER=logs"
set "LOG_FILE=document-downloader.log"
set "MAIN_CLASS=com.mcgowan.utilities.documentarchive.DocumentArchiveDownloader"
rem -------------------------------------

set "APP_HOME=%~dp0"
pushd "%APP_HOME%"

set "JAVA_EXE=java"
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
)

if not "%~1"=="" set "CONFIG_FILE=%~1"

if "%CONFIG_FILE%"=="" (
    echo ERROR: Pass a downloader properties file.
    echo Example: run-download.bat config\lawyers-download.properties
    popd
    exit /b 1
)

if not exist "%LOG_FOLDER%" mkdir "%LOG_FOLDER%"
set "FULL_LOG_FILE=%LOG_FOLDER%\%LOG_FILE%"

echo.
echo ==================================================
echo  Document Archive Downloader
echo ==================================================
echo  App folder : %CD%
echo  Config     : %CONFIG_FILE%
echo  App jar    : %APP_JAR%
echo  Lib folder : %LIB_FOLDER%
echo  Log file   : %FULL_LOG_FILE%
echo  Java       : %JAVA_EXE%
echo ==================================================
echo.

if not exist "%CONFIG_FILE%" (
    echo ERROR: Config file not found: %CONFIG_FILE%
    echo ERROR: Config file not found: %CONFIG_FILE% >> "%FULL_LOG_FILE%"
    popd
    exit /b 2
)

if not exist "%APP_JAR%" (
    echo ERROR: Application jar not found: %APP_JAR%
    echo Run build.bat first to create the jar.
    echo ERROR: Application jar not found: %APP_JAR% >> "%FULL_LOG_FILE%"
    popd
    exit /b 3
)

if not exist "%LIB_FOLDER%\jtds-1.2.2.jar" (
    echo ERROR: Required JDBC jar not found: %LIB_FOLDER%\jtds-1.2.2.jar
    echo ERROR: Required JDBC jar not found: %LIB_FOLDER%\jtds-1.2.2.jar >> "%FULL_LOG_FILE%"
    popd
    exit /b 4
)

echo ================================================== >> "%FULL_LOG_FILE%"
echo Started: %DATE% %TIME% >> "%FULL_LOG_FILE%"
echo App folder: %CD% >> "%FULL_LOG_FILE%"
echo Config: %CONFIG_FILE% >> "%FULL_LOG_FILE%"

"%JAVA_EXE%" -cp "%APP_JAR%;%LIB_FOLDER%\*" "%MAIN_CLASS%" "%CONFIG_FILE%" >> "%FULL_LOG_FILE%" 2>&1
set "EXIT_CODE=%ERRORLEVEL%"

echo Finished: %DATE% %TIME% ExitCode=%EXIT_CODE% >> "%FULL_LOG_FILE%"

if "%EXIT_CODE%"=="0" (
    echo Download job completed successfully.
) else (
    echo Download job failed. Check the log file.
)

echo Log file: %CD%\%FULL_LOG_FILE%
popd
exit /b %EXIT_CODE%
