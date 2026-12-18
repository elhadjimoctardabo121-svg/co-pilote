# CO-PILOTE (anciennement « Bras droit »)

Assistant Android personnel, en français : il lit votre agenda, tient vos tâches, planifie la journée, parle,
écoute, rappelle, relance, et montre l'essentiel dans un widget. Local, privé, gratuit, open source.

Statut : **version 0.14.0, en développement**. Tout fonctionne sur l'émulateur ; le test sur le vrai téléphone
(TECNO CAMON 40 PRO, 4 Go) reste à faire. Voir `docs/FIABILITE.md` pour ce qui est vérifié et ce qui ne l'est pas.

## Ce que fait l'application

| Fonction | État |
|---|---|
| Écran « Aujourd'hui » : agenda du téléphone + tâches placées dans les créneaux libres, charge de la journée | fait |
| Tâches : ajout, fait, report à demain ; score de priorité et planificateur par règles (pas d'IA) | fait |
| Voix : l'assistant parle (synthèse vocale Android) | fait |
| Voix : il écoute (Vosk, hors ligne) ; toute commande qui modifie des données demande confirmation | fait, accent non testé |
| Brief à 10:00, bilan à 20:00, rappels avant et à l'heure | fait |
| Relances des tâches importantes non faites (4 par jour au plus) | fait |
| Réglages : heures, avance des rappels, journée de travail, plages protégées, relances | fait |
| Modes Concentration et Repos, widget d'accueil | fait |
| Gmail en lecture seule (propositions de tâches, confirmation obligatoire) | fait, **connexion complète non testée** |
| IA locale (llama.cpp) pour comprendre le langage libre | moteur compilé (llama.cpp), import du modèle dans Réglages ; essayé sur émulateur avec un petit modèle (qualité médiocre) ; **facultatif, inactif sans fichier** |
| Export JSON, bilan chiffré, tâches non placées | fait (0.12.0) |
| Onglet Calendrier, notes vocales datées, voix mains libres | fait (0.14.0), dictée non testée à la voix |
| APK de diffusion signé | prêt à construire (clé à créer par vous), voir ci-dessous ; essayé sur émulateur signé avec une clé jetable |
| Finition visuelle (police, rouge brique) | non fait : attend vos choix |

L'ordre est toujours le même : le **planificateur déterministe** décide, l'IA ne fera que parler.

## Vie privée

- Tout reste sur le téléphone. Pas de compte, pas de serveur, pas de statistiques, pas de publicité.
- Le **seul** accès réseau est la lecture de Gmail, et seulement si vous le configurez et la lancez vous-même.
  Sans cela l'application ne contacte aucun serveur. La liste des permissions est dans `docs/FIABILITE.md`.
- Aucun secret dans le code ni dans git : clés de signature, `local.properties`, modèles et `.env` sont exclus par `.gitignore`.

## Prérequis (Windows)

- JDK 17 (`winget install EclipseAdoptium.Temurin.17.JDK`)
- SDK Android (outils en ligne de commande, `platform-tools`, plateforme 37.1, build-tools 36.0.0)
- Un téléphone en mode débogage USB, ou l'émulateur `tecno_camon40_api34`

## Compiler et tester

Première fois seulement : `.\scripts\recuperer-llama.ps1` (code de llama.cpp, 250 Mo) puis NDK 28.2.13676358 et CMake 3.31.6 (`sdkmanager`). La première compilation native dure plus de 20 minutes.

```powershell
.\verifier.ps1
```

Lance le contrôle de style (ktlint), l'analyse statique (detekt), les tests, puis produit
`app\build\outputs\apk\debug\app-debug.apk`.

## APK de diffusion (signé)

1. Une seule fois, sur votre machine : `.\scripts\creer-cle.ps1` (vous tapez le mot de passe, il n'est écrit nulle part dans git).
   **Sauvegardez `cle-diffusion.jks` et son mot de passe ailleurs** : perdus, plus aucune mise à jour ne pourra remplacer l'application installée.
2. `.\gradlew.bat :app:assembleRelease` donne `app/build/outputs/apk/release/app-release.apk` (≈ 40 Mo, code réduit par R8).
   Sans clé, Gradle produit `app-release-unsigned.apk`, qu'Android refuse d'installer.

## Installer sur un téléphone

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

À l'ouverture, l'application demande, avec explication : l'agenda, les notifications. Le micro n'est demandé qu'au
premier appui sur le bouton micro.

## Premiers réglages à faire

1. Onglet **Réglages** : saisir vos **plages protégées** (prière, repas, famille, sommeil). Rien n'est prérempli.
2. Pour la voix d'écoute : importer le modèle Vosk, voir `docs/GUIDE_MODELES.md`.
3. Pour Gmail : voir `docs/GMAIL.md` (identifiant OAuth dans `local.properties`).
4. Ajouter le widget : appui long sur l'écran d'accueil, Widgets, Bras droit.
5. Données de démonstration (émulateur seulement) : `demo\jour-type.ps1` crée un agenda fictif et des tâches.

## Documentation

- `ARCHITECTURE.md` : modules, flux de données, règles de conception
- `docs/FIABILITE.md` : ce qui est testé, ce qui ne l'est pas, limites connues, permissions
- `docs/GUIDE_MODELES.md` : modèle vocal Vosk, synthèse vocale, futur modèle de langage
- `docs/GMAIL.md` : brancher Gmail en lecture seule
- `LICENSES.md` : licences des dépendances, avec ce qui reste à confirmer
- `CHANGELOG.md` : historique, avec pour chaque version ce qui est vérifié et ce qui ne l'est pas
