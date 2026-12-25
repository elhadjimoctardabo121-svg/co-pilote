# CO-PILOTE

Assistant Android personnel, en français : il lit votre agenda, tient vos tâches et vos notes, planifie la journée,
parle, écoute, rappelle, relance, et montre l'essentiel dans un widget. Les décisions sont prises par des règles
fixes sur le téléphone ; le modèle de langage, facultatif et local, ne sert qu'à comprendre et à formuler.

Statut : **version 0.24.1** (25 décembre 2026), essayée sur un vrai téléphone (TECNO CAMON 40 Pro, Android 16).
Ce qui est vérifié et ce qui ne l'est pas : `docs/JOURNAL-MISE-A-JOUR.md` et `docs/FIABILITE.md`.

## Télécharger

L'APK signé (Android 8 ou plus) est dans les [versions publiées](https://github.com/elhadjimoctardabo121-svg/co-pilote/releases).
Sur le téléphone, autorisez l'installation depuis le navigateur ou le gestionnaire de fichiers, puis ouvrez le fichier.
Guide pas à pas : `docs/GUIDE-INSTALLATION.md`.

## Ce que fait l'application

- **Aujourd'hui** : agenda du téléphone (tous les comptes Google présents sur l'appareil), tâches et notes du jour,
  charge de la journée, carte « Ajouter un événement » à la voix ou au clavier (l'application pose les questions
  qui manquent, puis écrit dans l'agenda).
- **Calendrier** : mois avec un point sous chaque jour occupé, détail du jour, « Ajouter ce jour-là », modification et
  suppression des rendez-vous, y compris dans Google Agenda.
- **Tâches** : à faire, urgentes, en retard, faites ; tri par échéance, par priorité ou à la main.
- **Notes** : écrites ou dictées, avec ou sans rappel.
- **Rappels** : ceux que vous choisissez (2 h, 1 h 30, 1 h ou 30 min avant, à l'heure, ou aucun), répétés toutes les
  30 min jusqu'à l'heure. Une tâche sans heure est rappelée toutes les 30 min, dans la journée réglée, jusqu'à « Fait ».
  Ils sonnent application fermée et sont reprogrammés seuls après un redémarrage.
- **Voix** : reconnaissance d'Android sur l'appareil, avec Vosk (hors ligne, livré dans l'APK) en secours ;
  dictée longue (5 min, « Terminer ») ; toute modification demande confirmation.
- **Questions** : environ 2 100 questions types (« qu'est-ce que j'ai la semaine prochaine sur le budget ? »)
  traitées par des règles et une recherche dans l'agenda, les tâches et les notes.
- **Gmail en lecture seule** (facultatif) : connexion Google guidée ; propositions de tâches, toujours à confirmer.
- **Partage de tâches** : confier une tâche à une personne qui a CO-PILOTE, avec un code envoyé une fois par WhatsApp ;
  elle accepte ou refuse, et son « Fait » revient. Chiffré de téléphone à téléphone. Voir `docs/PARTAGE.md`.
- **Widget**, thèmes clair et sombre, mode secrétaire.
- **Abonnement** : 30 jours d'essai, puis 790 FCFA le mois (2 370 les 3 mois, 7 900 l'année), payés par Wave ou
  Orange Money ; code d'activation reçu par WhatsApp. L'assistant vocal, le modèle de langage, Gmail, le widget, le
  mode secrétaire et l'envoi de tâches à une personne (en recevoir est gratuit) sont réservés aux abonnés ; données, agenda, tâches, notes et rappels restent libres.
  Côté vendeur : `docs/ABONNEMENT.md`.

## Vie privée

- Agenda, tâches et notes restent sur le téléphone : pas de compte CO-PILOTE, pas de statistiques, pas de publicité.
  Seule exception : une tâche que vous confiez à une personne. Elle passe chiffrée par un serveur qui ne peut pas la
  lire (Supabase, Paris), et y est effacée dès sa réception, 30 jours au plus. Rien n'est envoyé à une IA en ligne.
- Accès réseau, seulement à votre demande : Google (connexion et lecture de Gmail, si vous la branchez), le serveur de
  partage et Firebase, de Google, qui envoie au téléphone un signal vide (si vous ajoutez une personne), et
  huggingface.co (téléchargement unique du modèle de langage, environ 1,3 Go, si vous le choisissez).
- Aucun secret dans le code ni dans git : clés de signature, `local.properties`, modèles et `.env` sont exclus par `.gitignore`.
- Politique de confidentialité : https://elhadjimoctardabo121-svg.github.io/co-pilote/confidentialite.html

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
2. `.\gradlew.bat :app:assembleRelease` donne `app/build/outputs/apk/release/app-release.apk` (≈ 84 Mo avec le modèle vocal, code réduit par R8).
   Sans clé, Gradle produit `app-release-unsigned.apk`, qu'Android refuse d'installer.

## Installer sur un téléphone

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

À l'ouverture, l'application demande, avec explication : l'agenda, les notifications. Le micro n'est demandé qu'au
premier appui sur le bouton micro.

## Premiers réglages à faire

1. Onglet **Réglages** : saisir vos **plages protégées** (prière, repas, famille, sommeil). Rien n'est prérempli.
2. Pour compiler vous-même : placer le modèle Vosk français dans `app/src/main/assets/vosk/` (voir `docs/JOURNAL-MISE-A-JOUR.md`).
3. Pour Gmail : voir `docs/GMAIL.md` (identifiant OAuth dans `local.properties`). Pour le partage : `docs/PARTAGE.md`.
4. Ajouter le widget : appui long sur l'écran d'accueil, Widgets, CO-PILOTE.
5. Données de démonstration (émulateur seulement) : `demo\jour-type.ps1` crée un agenda fictif et des tâches.

## Documentation

- `ARCHITECTURE.md` : modules, flux de données, règles de conception
- `docs/FIABILITE.md` : ce qui est testé, ce qui ne l'est pas, limites connues, permissions
- `docs/GUIDE-INSTALLATION.md` : installer et mettre à jour, pas à pas
- `docs/PARTAGE.md` : confier une tâche, serveur, chiffrement
- `docs/ABONNEMENT.md` : mode d'emploi du vendeur
- `docs/GUIDE_MODELES.md` : modèle vocal Vosk, synthèse vocale, modèle de langage
- `docs/GMAIL.md` : brancher Gmail en lecture seule
- `LICENSES.md` : licences des dépendances, avec ce qui reste à confirmer
- `CHANGELOG.md` : résumé des versions ; détail depuis la 0.16.0 dans `docs/JOURNAL-MISE-A-JOUR.md`
