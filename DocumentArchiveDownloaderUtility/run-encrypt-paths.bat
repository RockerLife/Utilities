@echo off
setlocal

set "CONFIG_FILE=config\document-path-encryptor.properties"
set "APP_JAR=dist\DocumentPathEncryptor.jar"
set "LIB_FOLDER=lib"
set "LOG_FOLDER=logs"
set "LOG_FILE=document-path-encryptor.log"
set "MAIN_CLASS=com.mcgowan.utilities.documentarchive.DocumentPathEncryptor"

set "APP_HOME=%~dp0"
pushd "%APP_HOME%"

set "JAVA_EXE=java"
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
)
if not "%~1"=="" set "CONFIG_FILE=%~1"

if "%CONFIG_FILE%"=="" (
    echo ERROR: Pass a path-encryptor properties file.
    echo Example: run-encrypt-paths.bat config\document-path-encryptor.properties
    popd
    exit /b 1
)

if not exist "%LOG_FOLDER%" mkdir "%LOG_FOLDER%"
set "FULL_LOG_FILE=%LOG_FOLDER%\%LOG_FILE%"

echo.
echo ==================================================
echo  Document Path Encryptor
echo ==================================================
echo  App folder : %CD%
echo  Config     : %CONFIG_FILE%
echo  App jar    : %APP_JAR%
echo  Log file   : %FULL_LOG_FILE%
echo  Java       : %JAVA_EXE%
echo ==================================================
echo.

if not exist "%CONFIG_FILE%" (
    echo ERROR: Config file not found: %CONFIG_FILE%
    popd
    exit /b 2
)
if not exist "%APP_JAR%" (
    echo ERROR: Application jar not found: %APP_JAR%
    echo Run build.bat first to create the jar.
    popd
    exit /b 3
)
if not exist "%LIB_FOLDER%\jtds-1.2.2.jar" (
    echo ERROR: Required JDBC jar not found: %LIB_FOLDER%\jtds-1.2.2.jar
    popd
    exit /b 4
)
if not defined DOCUMENT_STORAGE_KEY (
    echo ERROR: DOCUMENT_STORAGE_KEY is not set.
    popd
    exit /b 5
)

echo ================================================== >> "%FULL_LOG_FILE%"
echo Started: %DATE% %TIME% >> "%FULL_LOG_FILE%"
echo Config: %CONFIG_FILE% >> "%FULL_LOG_FILE%"

"%JAVA_EXE%" -cp "%APP_JAR%;%LIB_FOLDER%\*" "%MAIN_CLASS%" "%CONFIG_FILE%" >> "%FULL_LOG_FILE%" 2>&1
set "EXIT_CODE=%ERRORLEVEL%"
echo Finished: %DATE% %TIME% ExitCode=%EXIT_CODE% >> "%FULL_LOG_FILE%"

if "%EXIT_CODE%"=="0" (
    echo Path encryption job completed successfully.
) else (
    echo Path encryption job failed. Check the log file.
)
echo Log file: %CD%\%FULL_LOG_FILE%
popd
exit /b %EXIT_CODE%
