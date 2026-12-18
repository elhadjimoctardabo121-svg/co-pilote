# Architecture (version 0.10.0)

```
:app ──────────────────►  :core:ui      thème bleu nuit / blanc / beige, contraste ≥ 4,5:1 testé
  │ écrans, alarmes, voix,
  │ Gmail, widget, Hilt
  ├────────────────────►  :core:data    Room (catégories, tâches), agenda du téléphone, dépôts
  │                          │
  └────────────────────►  :core:domain  Kotlin pur (JVM), aucune dépendance Android
                             ▲
                             └── :core:data en dépend
```

## Règle d'or

**Le cerveau est un code déterministe en Kotlin pur** (`:core:domain`) : créneaux libres, score de priorité, plan,
charge, report, rappels, relances, modes, analyse des commandes vocales, analyse des e-mails. Même entrée, même sortie,
testable sans téléphone. Le futur modèle de langage (P4) ne sera qu'une interface de langage : il traduira une phrase
en commande stricte, validée par le code, et ne calculera jamais une date ou un score. Sans lui, tout fonctionne.

## Ce que contient `:core:domain`

| Paquet | Rôle |
|---|---|
| `planning` | `Planificateur` (créneaux libres, tampon de 15 %, plages protégées), `ScorePriorite` (0,40 urgence + 0,30 importance + 0,20 risque + 0,10 ancienneté + bonus de dépendance), `Plan`, charge (légère, normale, chargée, surcharge), `Reajustement`, `Report`, `Previsions`, `Phrases` |
| `voix` | `AnalyseurCommande` (règles, pas d'IA), `Commande`, `Confirmation` (oui / non), `Brief` (textes dits) |
| `rappels` | `Rappels` (brief, bilan, avant et à l'heure), `Insistance` (relances) |
| `reglages` | `Reglages` : valeurs validées, texte de sauvegarde tolérant aux erreurs |
| `modes` | `Modes` (Normal, Concentration, Repos), vue du widget |
| `langage` | `Interprete` : règles d'abord, puis modèle local (interface `ModeleLangage`), grammaire GBNF, relecture stricte, refus de tout ce qui n'est pas dans la phrase dite |
| `courriel` | `AnalyseCourriel` : e-mail = donnée non fiable, ne produit qu'une proposition |

## Ce que contient `:app`

| Paquet | Rôle |
|---|---|
| `feature/aujourdhui`, `taches`, `reglages`, `courriels` | Écrans Compose et leurs ViewModels |
| `rappels` | `Programmateur` (recalcule et confie les alarmes à AlarmManager), `AlarmeReceiver` (compose la phrase à la sonnerie, applique le mode, notifie, parle, reprogramme), `DemarrageReceiver` (redémarrage, changement d'heure), `PlanDuJour`, `Notifications` |
| `voix` | `Voix` (synthèse Android), `Ecoute` (Vosk), `ModeleVosk` (import du modèle avec vérification SHA-256), `ExecuteurCommande` |
| `gmail` | `GmailAcces` (OAuth + PKCE, AppAuth), `CoffreJetons` (Keystore), `GmailClient`, `GmailJson` |
| `modes`, `reglages` | Dépôts locaux (préférences privées) |
| `widget` | Widget Glance et son bouton |

## Le trajet d'un rappel

1. Agenda, tâches, réglages ou mode changent → `Programmateur.reprogrammer` recalcule les rappels des 36 prochaines
   heures (domaine) et pose ou retire les alarmes (clés stables, pas de doublon). Le widget est redessiné.
2. L'alarme sonne → `AlarmeReceiver` relit l'état **du moment** (la tâche est-elle encore à faire ?), compose la phrase
   avec le domaine, demande au mode ce qui est permis (notifier, parler), puis reprogramme la suite.
3. Redémarrage, changement d'heure ou de fuseau, mise à jour de l'application → `DemarrageReceiver` reprogramme tout.

## Choix de conception

- Heures stockées en millisecondes UTC ; affichage en `Africa/Dakar` (UTC+0). Le fuseau n'est pas un réglage.
- Journée de 24 h, semaine commençant le lundi, tout en français.
- Base Room `bras-droit.db`, version 2, schémas exportés dans `core/data/schemas/`. 8 catégories créées au premier lancement.
- `minSdk` 26, `compileSdk` 37.1, `targetSdk` 36. Alarmes exactes avec `USE_EXACT_ALARM` (installation directe ; le Play
  Store la réserve aux applis de réveil et d'agenda).
- Les réglages et le mode sont de petits textes dans des préférences privées ; un texte abîmé redonne les valeurs par défaut.
- Toute action qui modifie des données par la voix, ou à partir d'un e-mail, demande une confirmation explicite.
- Un mode a toujours une fin ; un rappel relit l'état au moment de sonner.
- Réseau : voir `docs/FIABILITE.md` (permissions) et `docs/GMAIL.md`.

## Ce qui n'existe pas encore

L'essai du moteur de langage avec un vrai modèle (llama.cpp est compilé : `app/src/main/cpp`, `langage/PontLlama`, `langage/MoteurLocal`), l'export des données, la finition visuelle et l'APK de diffusion (P6).
