# BYTECRYPT — One-Command Launcher (Java 21 Engine + Built Neon Cyber-Dungeon UI)
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root

Write-Host "=== BYTECRYPT: Compiling Java 21 Engine ===" -ForegroundColor Cyan
New-Item -ItemType Directory -Force -Path "backend/build" | Out-Null
$javaFiles = Get-ChildItem -Path "backend/src" -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }
javac -d backend/build $javaFiles
if ($LASTEXITCODE -ne 0) { throw "Java compilation failed!" }

if (-not (Test-Path "frontend/dist/index.html")) {
    Write-Host "=== Building Frontend Bundle ===" -ForegroundColor Cyan
    Push-Location frontend
    if (-not (Test-Path "node_modules")) {
        npm install --cache "$env:TEMP\bytecrypt-npm-cache"
    }
    npm run build
    Pop-Location
}

Write-Host "=== Launching BYTECRYPT at http://localhost:8080 ===" -ForegroundColor Green
java -cp backend/build bytecrypt.server.ByteCryptServer
