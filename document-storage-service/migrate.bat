@echo off
setlocal
cd /d "%~dp0"

if not exist config\document-migration.properties (
  echo Missing config\document-migration.properties
  echo Copy config\document-migration.properties.example and set production values.
  exit /b 1
)

java -cp "dist\DocumentMigrationClient.jar;dist\DocumentStorageClient.jar" com.protexure.storage.migration.DocumentMigrationClient config\document-migration.properties
