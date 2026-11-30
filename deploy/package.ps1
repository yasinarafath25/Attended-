# Builds the server and creates build\attendants-deploy.tar.gz to upload to your Linux server.
# Run from the project folder:   powershell -ExecutionPolicy Bypass -File deploy\package.ps1
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot

Push-Location $root
try {
    & .\gradlew.bat :server:installDist --console=plain -q
    if ($LASTEXITCODE -ne 0) { throw "Server build failed" }

    $out = Join-Path $root "build\attendants-deploy"
    if (Test-Path $out) { Remove-Item -Recurse -Force $out }
    New-Item -ItemType Directory -Force $out | Out-Null

    Copy-Item deploy\docker-compose.yml, deploy\Caddyfile, deploy\Dockerfile, deploy\.env.example -Destination $out
    Copy-Item -Recurse server\build\install\server (Join-Path $out "server")

    # tar.gz (not .zip): Windows PowerShell's zip writes backslashes in paths, which breaks on Linux.
    $archive = Join-Path $root "build\attendants-deploy.tar.gz"
    if (Test-Path $archive) { Remove-Item -Force $archive }
    $tar = Join-Path $env:SystemRoot "System32\tar.exe"
    & $tar -czf $archive -C $out .
    if ($LASTEXITCODE -ne 0) { throw "Packing failed" }
    Write-Host "Created $archive"
} finally {
    Pop-Location
}
