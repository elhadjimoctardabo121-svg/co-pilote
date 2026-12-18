# Architecture (état de la phase P0)

```
:app  ──────────────►  :core:ui      thème bleu nuit / blanc / beige, palette testée
  │  (Hilt, navigation,
  │   écran Aujourd'hui)
  ├────────────────────►  :core:data    Room : catégories, tâches, schéma exporté, Hilt
  │                          │
  └────────────────────►  :core:domain  Kotlin pur (JVM), sans dépendance Android
                             ▲
                             └── :core:data en dépend
```

## Règle de dépendance

`:core:domain` ne dépend de rien d'Android. Le planificateur déterministe, l'analyseur de commandes
et les règles d'insistance y vivront (P1 à P3). Les adaptateurs (base, voix, LLM, Gmail) implémentent
des interfaces définies dans le domaine : retirer le LLM ne casse donc rien.

## Choix de P0

- Heures stockées en millisecondes UTC ; l'affichage applique `Africa/Dakar`.
- `minSdk` 26, `compileSdk` 37.1 (exigé par les bibliothèques Compose actuelles), `targetSdk` 36 pour l'instant.
  Le passage du `targetSdk` à la dernière version stable sera décidé avant P3 (comportement des alarmes exactes).
- Aucune permission, aucun accès réseau, `allowBackup=false`.
- Base : `bras-droit.db`, 8 catégories insérées à la création. Schéma versionné dans `core/data/schemas/`.
- Un seul écran pour l'instant ; les modules `:feature:*` seront extraits quand il y aura plusieurs fonctionnalités.
