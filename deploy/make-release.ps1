# Builds the signed release APK that you give to employees.
# Run from the project folder:   powershell -ExecutionPolicy Bypass -File deploy\make-release.ps1
#
# First run only: creates your signing key (release-key.jks) and keystore.properties.
# BACK UP release-key.jks AND THE PASSWORD (e.g. Google Drive + paper). If they are lost,
# phones can never install an update of the app; everyone must uninstall and reinstall.
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Push-Location $root
try {
    # Gradle 8.13 needs JDK 17-21.
    $jdk = Get-ChildItem "C:\Program Files\Eclipse Adoptium" -Directory -Filter "jdk-21*" -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($jdk) { $env:JAVA_HOME = $jdk.FullName }
    $keytool = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME "bin\keytool.exe" } else { "keytool" }

    if (-not (Test-Path "keystore.properties")) {
        Write-Host "Creating your app signing key (first time only)." -ForegroundColor Cyan
        $secure = Read-Host "Choose a password (at least 8 characters) and WRITE IT DOWN" -AsSecureString
        $plain = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure))
        if ($plain.Length -lt 8) { throw "Password must be at least 8 characters." }
        $company = Read-Host "Company name (shown inside the key, e.g. 9 Star BD)"
        if (Test-Path "release-key.jks") { throw "release-key.jks already exists but keystore.properties is missing. Restore keystore.properties instead of making a new key." }
        & $keytool -genkeypair -v -keystore release-key.jks -alias attendants -keyalg RSA -keysize 2048 -validity 10000 `
            -storepass $plain -keypass $plain -dname "CN=$company, O=$company, C=BD"
        if ($LASTEXITCODE -ne 0) { throw "Key creation failed" }
        @(
            "storeFile=release-key.jks",
            "storePassword=$plain",
            "keyAlias=attendants",
            "keyPassword=$plain"
        ) | Set-Content -Encoding ASCII keystore.properties
        Write-Host "Created release-key.jks and keystore.properties (both are kept out of GitHub)." -ForegroundColor Green
        Write-Host "BACK UP release-key.jks and your password now." -ForegroundColor Yellow
    }

    & .\gradlew.bat :composeApp:assembleRelease --console=plain -q
    if ($LASTEXITCODE -ne 0) { throw "Release build failed" }

    $apk = Get-ChildItem "composeApp\build\outputs\apk\release\*.apk" | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $apk) { throw "No release APK produced" }
    if ($apk.Name -like "*unsigned*") { throw "APK is unsigned - check keystore.properties" }
    $out = Join-Path $root "build\Attendants.apk"
    Copy-Item $apk.FullName $out -Force
    Write-Host "Ready: $out  (send this file to employees)" -ForegroundColor Green
} finally {
    Pop-Location
}
