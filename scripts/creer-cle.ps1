# Crée la clé de signature de l'APK de diffusion. À lancer UNE FOIS, par vous, sur votre machine.
# Les mots de passe sont saisis ici, jamais écrits dans un message ni dans git.
# Fichiers créés (tous ignorés par git) : cle-diffusion.jks et keystore.properties à la racine du projet.
# SAUVEGARDEZ cle-diffusion.jks et le mot de passe ailleurs : sans eux, aucune mise à jour future ne pourra remplacer l'application installée.
$ErrorActionPreference = 'Stop'
if (-not $PSScriptRoot) { throw "Lancez le fichier, ne le collez pas : cd dans le dossier bras-droit puis .\scripts\creer-cle.ps1" }
$racine = Split-Path -Parent $PSScriptRoot
$jks = Join-Path $racine 'cle-diffusion.jks'
if (Test-Path $jks) { throw "cle-diffusion.jks existe déjà : rien n'a été modifié." }
$mdp = Read-Host 'Mot de passe de la clé (12 caractères minimum)' -AsSecureString
$clair = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($mdp))
if ($clair.Length -lt 12) { throw 'Mot de passe trop court.' }
$keytool = $null
if ($env:JAVA_HOME) { $keytool = Join-Path $env:JAVA_HOME 'bin\keytool.exe' }
if (-not $keytool -or -not (Test-Path $keytool)) {
  $trouve = Get-ChildItem 'C:\Program Files\Eclipse Adoptium\*\bin\keytool.exe' -ErrorAction SilentlyContinue | Select-Object -First 1
  if ($trouve) { $keytool = $trouve.FullName } else { $keytool = 'keytool' }
}
$arguments = @('-genkeypair', '-keystore', $jks, '-alias', 'bras-droit', '-keyalg', 'RSA', '-keysize', '4096',
  '-validity', '9125', '-storepass', $clair, '-keypass', $clair, '-dname', 'CN=Bras droit')
& $keytool @arguments
if ($LASTEXITCODE -ne 0) { throw 'keytool a échoué.' }
@"
storeFile=cle-diffusion.jks
storePassword=$clair
keyAlias=bras-droit
keyPassword=$clair
"@ | Set-Content -Encoding ascii (Join-Path $racine 'keystore.properties')
Write-Host 'Clé créée. Construisez avec : .\gradlew.bat :app:assembleRelease'
