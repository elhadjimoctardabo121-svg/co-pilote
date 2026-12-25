# Licences des dépendances

Règle du projet : uniquement des composants sous licence libre (Apache 2.0, MIT, BSD), vérifiés **avant** adoption.
Les versions exactes sont dans `gradle/libs.versions.toml`.

| Composant | Rôle | Licence | Livré dans l'APK |
|---|---|---|---|
| Kotlin, kotlinx.coroutines | Langage, concurrence | Apache 2.0 | oui |
| AndroidX (Compose, Material 3, Activity, Navigation, Lifecycle) | Interface | Apache 2.0 | oui |
| AndroidX Room | Base de données locale | Apache 2.0 | oui |
| Dagger / Hilt, AndroidX Hilt | Injection de dépendances | Apache 2.0 | oui |
| Firebase Cloud Messaging 26.0.3 (sonnette du partage) | Signal « il y a du courrier » | Apache 2.0 (POM lu le 2026-12-25) | oui |
| Services Google Play (`play-services-base`, `-tasks`, `-cloud-messaging`), tirés par Firebase | Réception du signal | **Android Software Development Kit License, non libre** (POM lu le 2026-12-25) | oui |
| JUnit 4 | Tests unitaires | EPL 1.0 | **non** (tests seulement) |
| Gradle, Android Gradle Plugin, KSP | Outils de build | Apache 2.0 | non |
| ktlint (plugin ktlint-gradle) | Style du code | MIT | non |
| detekt 2.0.0-alpha.8 | Analyse statique | Apache 2.0 | non (version alpha, outil de développement seulement) |

## À vérifier avant adoption (phases suivantes)

- Vosk (P2b, **licences vérifiées le 2026-12-18 ; bibliothèque embarquée, modèle importé par l'utilisateur et jamais distribué avec l'application**) : bibliothèque `com.alphacephei:vosk-android` (dernière version 0.3.75 sur Maven Central), Apache 2.0 d'après son POM ; modèle `vosk-model-small-fr-0.22` (41 Mo), Apache 2.0 d'après la page officielle des modèles. Taux d'erreur annoncé : 23,95 % (Common Voice), 19,30 % (MTEDx), 27,25 % (podcasts) : les commandes vocales se tromperont souvent, donc toute action qui modifie des données demandera confirmation.
- llama.cpp b13455 : **MIT, fichier LICENSE officiel lu** dans le dépôt cloné (« Copyright 2023-2026 The ggml authors »). Il est compilé dans l'APK ; le texte de la licence doit accompagner toute distribution. Le dossier `licenses/` du dépôt llama.cpp (JSON for Modern C++, shaderc…) concerne des composants non embarqués par notre configuration, **non relu composant par composant**.
- Qwen3-0.6B (GGUF, dépôt ggml-org) : **Apache 2.0, lu dans la fiche du dépôt** (2026-12-18). Qwen3-1.7B : **Apache 2.0, lu dans l'en-tête de la fiche officielle Qwen/Qwen3-1.7B** (2026-12-18). Aucun modèle de langage n'est livré dans l'APK ; le modèle vocal Vosk français (Apache 2.0) l'est depuis la 0.17.0.
- Police Inter ou Plus Jakarta Sans (OFL, P6).
- AppAuth pour Android (`net.openid:appauth` 0.11.1, connexion OAuth de Gmail) : **Apache 2.0, fichier LICENSE du dépôt officiel lu** (2026-12-18).
- `org.json:json` 20240303 : **tests seulement**, jamais embarqué (l'application utilise l'org.json fourni par Android). Sa licence (« JSON License », qui interdit de « faire le mal ») n'est pas une licence libre au sens strict ; si vous voulez une règle stricte, on la remplace dans les tests.
- Jetpack Glance (`androidx.glance:glance-appwidget` 1.2.0) : **Apache 2.0 d'après le POM publié par Google** ; sa copie de protobuf (`glance-appwidget-external-protobuf`) est sous **BSD-3-Clause** (même POM). Vérifié le 2026-12-18.
- JNA 5.18.1 (dépendance de `vosk-android`) : **double licence « LGPL 2.1 ou ultérieure » ou « Apache 2.0 », à votre choix** (fichier LICENSE du dépôt et POM Maven lus, 2026-12-18). Le projet retient **Apache 2.0**.

## Remarques honnêtes

Depuis la 0.24.1, la règle « uniquement des licences libres » a **une exception** : les bibliothèques Services Google Play, nécessaires à la sonnette Firebase. Elles sont gratuites et distribuables dans une application, mais leur code n'est pas libre.

JUnit est sous EPL 1.0, qui n'est ni Apache, ni MIT, ni BSD. Il n'est utilisé que pour les tests et n'est jamais embarqué dans l'application livrée. Si tu préfères une règle stricte, on pourra le remplacer (par exemple par Kotest, Apache 2.0).
