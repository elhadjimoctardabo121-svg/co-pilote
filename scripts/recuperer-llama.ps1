# Récupère le code de llama.cpp à la version figée utilisée par le moteur local (non versionné dans git : 250 Mo).
# Usage : .\scripts\recuperer-llama.ps1
$ErrorActionPreference = "Stop"
$tag = "b13455"
$commit = "752103e9522e2b61f4b71d76f96d0487a1cadb87"
$dest = Join-Path $PSScriptRoot "..\app\src\main\cpp\llama.cpp"
if (Test-Path (Join-Path $dest "CMakeLists.txt")) { Write-Output "llama.cpp déjà présent."; exit 0 }
git -c core.longpaths=true clone --depth 1 --branch $tag https://github.com/ggml-org/llama.cpp.git $dest
$obtenu = git -C $dest rev-parse HEAD
if ($obtenu -ne $commit) { Write-Error "Commit inattendu : $obtenu (attendu $commit)."; exit 1 }
Write-Output "llama.cpp $tag récupéré ($commit)."
