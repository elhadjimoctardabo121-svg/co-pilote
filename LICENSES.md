# Licences des dépendances

Règle du projet : uniquement des composants sous licence libre (Apache 2.0, MIT, BSD), vérifiés **avant** adoption.
Les versions exactes sont dans `gradle/libs.versions.toml`.

| Composant | Rôle | Licence | Livré dans l'APK |
|---|---|---|---|
| Kotlin, kotlinx.coroutines | Langage, concurrence | Apache 2.0 | oui |
| AndroidX (Compose, Material 3, Activity, Navigation, Lifecycle) | Interface | Apache 2.0 | oui |
| AndroidX Room | Base de données locale | Apache 2.0 | oui |
| Dagger / Hilt, AndroidX Hilt | Injection de dépendances | Apache 2.0 | oui |
| JUnit 4 | Tests unitaires | EPL 1.0 | **non** (tests seulement) |
| Gradle, Android Gradle Plugin, KSP | Outils de build | Apache 2.0 | non |
| ktlint (plugin ktlint-gradle) | Style du code | MIT | non |
| detekt 2.0.0-alpha.8 | Analyse statique | Apache 2.0 | non (version alpha, outil de développement seulement) |

## À vérifier avant adoption (phases suivantes)

- Vosk et son modèle `vosk-model-small-fr` (P2) : licence du code et du modèle à confirmer sur les dépôts officiels.
- llama.cpp (MIT) et les modèles Qwen3 (P4) : licence exacte du dépôt Hugging Face à confirmer.
- AppAuth (P2b), Jetpack Glance (P5), police Inter ou Plus Jakarta Sans (OFL, P6).

## Remarque honnête

JUnit est sous EPL 1.0, qui n'est ni Apache, ni MIT, ni BSD. Il n'est utilisé que pour les tests et n'est jamais embarqué dans l'application livrée. Si tu préfères une règle stricte, on pourra le remplacer (par exemple par Kotest, Apache 2.0).
