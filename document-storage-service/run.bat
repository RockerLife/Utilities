@echo off
setlocal
cd /d "%~dp0"

if not exist config\document-storage.properties (
  echo Missing config\document-storage.properties
  echo Copy config\document-storage.properties.example and set production values.
  exit /b 1
)

java -cp "dist\DocumentStorageService.jar;lib\*" com.protexure.storage.DocumentStorageServer config\document-storage.properties
