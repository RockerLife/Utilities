@echo off
setlocal
cd /d "%~dp0"

if not exist build\classes mkdir build\classes
if not exist build\client-classes mkdir build\client-classes
if not exist build\migration-classes mkdir build\migration-classes
if not exist dist mkdir dist

dir /s /b src\*.java > build\sources.txt
javac -source 1.8 -target 1.8 -Xlint:none -d build\classes @build\sources.txt
if errorlevel 1 exit /b 1

jar cfe dist\DocumentStorageService.jar com.protexure.storage.DocumentStorageServer -C build\classes .
if errorlevel 1 exit /b 1

dir /s /b client-src\*.java > build\client-sources.txt
javac -source 1.8 -target 1.8 -Xlint:none -d build\client-classes @build\client-sources.txt
if errorlevel 1 exit /b 1

jar cf dist\DocumentStorageClient.jar -C build\client-classes .
if errorlevel 1 exit /b 1

dir /s /b migration-src\*.java > build\migration-sources.txt
javac -source 1.8 -target 1.8 -Xlint:none -cp build\client-classes -d build\migration-classes @build\migration-sources.txt
if errorlevel 1 exit /b 1

jar cfe dist\DocumentMigrationClient.jar com.protexure.storage.migration.DocumentMigrationClient -C build\migration-classes .
if errorlevel 1 exit /b 1

echo Built service, client and migration JARs under dist\
