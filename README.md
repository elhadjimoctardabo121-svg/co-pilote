# Bras droit

Assistant Android personnel : agenda, tâches, planning de la journée, voix et rappels insistants.
Local, privé, gratuit, open source. Statut : **P0 (fondations)**, l'application s'ouvre mais n'a pas encore de fonctions.

## Prérequis (Windows)

- JDK 17 (`winget install EclipseAdoptium.Temurin.17.JDK`)
- SDK Android (outils en ligne de commande, `platform-tools`, plateforme 37.1, build-tools 36.0.0)
- Un téléphone en mode débogage USB, ou l'émulateur `tecno_camon40_api34`

## Compiler et tester

```powershell
.\verifier.ps1
```

Cela lance les tests puis produit `app\build\outputs\apk\debug\app-debug.apk`.

## Installer sur un téléphone

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

## Sécurité

Aucun secret n'est versionné : clés de signature, `local.properties`, modèles `.gguf` et fichiers `.env` sont exclus par `.gitignore`.

Voir aussi : `ARCHITECTURE.md`, `LICENSES.md`, `CHANGELOG.md`.
