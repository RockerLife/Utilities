@echo off
setlocal

rem Removes generated folders only. Source, config, lib, dist jar, and scripts stay.

set "APP_HOME=%~dp0"
pushd "%APP_HOME%"

echo Cleaning generated folders from %CD%

if exist "bin" rmdir /s /q "bin"
if exist "build" rmdir /s /q "build"

echo Done. The runnable jar remains in dist.
popd
exit /b 0
