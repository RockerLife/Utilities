@echo off
setlocal
cd /d "%~dp0"

if not exist config\document-storage.properties (
  copy /y config\document-storage.properties.example config\document-storage.properties >nul
  powershell -NoProfile -Command "$bytes=New-Object byte[] 32; $rng=[Security.Cryptography.RandomNumberGenerator]::Create(); try {$rng.GetBytes($bytes)} finally {$rng.Dispose()}; $path='config\document-storage.properties'; $text=[IO.File]::ReadAllText($path).Replace('CHANGE_ME_WITH_AT_LEAST_32_RANDOM_CHARACTERS',[Convert]::ToBase64String($bytes)); [IO.File]::WriteAllText($path,$text,[Text.Encoding]::ASCII)"
  if errorlevel 1 (
    echo Could not generate a secure API key in config\document-storage.properties
    exit /b 1
  )
  echo Created config\document-storage.properties with a random API key.
  echo Set secure.document.root and the JDBC values, then run this command again.
  exit /b 1
)

if not exist dist\DocumentStorageService.jar call build.bat
if errorlevel 1 exit /b 1

java -cp "dist\DocumentStorageService.jar;lib\*" com.protexure.storage.DocumentStorageServer config\document-storage.properties
