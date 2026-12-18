# Journal des changements

## 0.2.0 — P1 Agenda, tâches et planificateur (2026-12-18)

- Planificateur déterministe en Kotlin pur (créneaux libres, score de priorité, charge, prévisions 7 jours, réajustement, règle de report) : 94 tests unitaires verts.
- Lecture de l'agenda du téléphone (`READ_CALENDAR`, aucun compte, aucun réseau).
- Écran « Aujourd'hui » : prochain événement avec compte à rebours, niveau de charge, propositions, conflits, journée chronologique.
- Écran « Tâches » : ajout (durée, importance, effort, échéance, catégorie), « Fait », « Reporter à demain ».
- Base Room v2 (énergie, nombre de reports) : migration 1→2 vérifiée sur l'émulateur, données conservées.
- Démo rejouable avec agenda fictif : `demo/jour-type.ps1` (option `-Surcharge`).
- Limites : testé sur émulateur uniquement ; plages protégées non renseignées ; sélection des calendriers non faite.


## 0.1.0 — P0 Fondations (2026-12-18)

- Projet Gradle multi-modules : `:app`, `:core:domain`, `:core:data`, `:core:ui`.
- Thème Material 3 bleu nuit, blanc et beige (clair et sombre), contrastes vérifiés par test (≥ 4,5:1).
- Base Room avec les 8 catégories par défaut ; schéma exporté.
- Hilt en place ; écran « Aujourd'hui » vide avec bouton micro inerte.
- Icône adaptative originale.
- Testé : 3 tests unitaires verts, APK debug installé et lancé dans l'émulateur Android 14.
