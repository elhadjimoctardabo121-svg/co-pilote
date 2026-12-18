# Vérification locale : tests unitaires puis compilation debug.
# Usage : .\verifier.ps1
$ErrorActionPreference = "Stop"
$jdk = Get-ChildItem "C:\Program Files\Eclipse Adoptium" -Directory -Filter "jdk-17*" | Select-Object -First 1
if (-not $env:JAVA_HOME -and $jdk) { $env:JAVA_HOME = $jdk.FullName }
Set-Location $PSScriptRoot

.\gradlew.bat ktlintCheck detekt :core:domain:test :core:ui:testDebugUnitTest :core:data:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug --console=plain
if ($LASTEXITCODE -ne 0) { Write-Error "Vérification échouée."; exit 1 }
Write-Output "Vérification réussie : tests verts, APK debug : app\build\outputs\apk\debug\app-debug.apk"
