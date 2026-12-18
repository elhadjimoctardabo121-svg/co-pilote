# Journal des changements

## 0.4.0 — P2b Voix : écouter avec Vosk (2026-12-18)

- Reconnaissance vocale hors ligne Vosk (bibliothèque 0.3.75, modèle `vosk-model-small-fr-0.22`) : le bouton micro écoute une phrase, l'affiche pendant qu'on parle, puis exécute la commande. Le son n'est ni enregistré ni envoyé.
- Le modèle n'est pas dans l'application : l'utilisateur importe l'archive (« Importer le modèle vocal »). Son SHA-256 est vérifié ; une autre archive est refusée et effacée. Chemins `../` dans l'archive refusés.
- **Confirmation** : toute commande dite à voix haute qui modifie des données (ajout, « c'est fait », report) est répétée, puis attend « oui » ou « non » (boutons ou voix). Dans le doute, c'est non. Les commandes tapées au clavier n'en ont pas besoin. 7 tests ; 120 tests au total.
- Permission `RECORD_AUDIO` demandée au premier appui sur le micro. Toujours aucune permission réseau.
- **Vérifié sur l'émulateur** : import du modèle avec contrôle d'empreinte, chargement du modèle par Vosk, passage à « J'écoute… ».
- **Non vérifié** : la reconnaissance elle-même (l'émulateur n'a pas de micro), la précision avec votre accent, le temps de chargement sur le TECNO (4 Go), les boutons Oui/Non à l'écran. À tester sur votre téléphone.
- Le SHA-256 du modèle a été calculé sur le fichier téléchargé : le site ne publie pas d'empreinte. Il garantit qu'on importe le fichier examiné, pas qu'il est authentique.

## 0.3.0 — P2a Voix : parler et comprendre des commandes (2026-12-18)

- Analyseur de commandes françaises par règles (quoi maintenant, ma journée, bilan, ajoute, fait, reporte, répète, silence) ; les titres gardent leurs accents. 18 tests.
- Textes du brief du matin, du bilan et de « quoi maintenant » générés à partir du plan, sans rien inventer.
- Lecture à voix haute par la synthèse d'Android, en français ; message à l'écran si la voix française manque.
- Carte « Votre bras droit » : boutons et champ de commande écrite ; la réponse reste affichée.
- Une tâche n'est désignée que si un seul titre correspond ; sinon l'assistant le dit.
- **Pas encore fait** : reconnaissance vocale Vosk (micro inerte), brief automatique à 10:00 et bilan à 20:00, rappels (P3). Raison pour Vosk : l'émulateur n'a pas de micro, je ne peux pas le tester honnêtement.
- **Non vérifié** : la qualité de la voix sur le TECNO. L'émulateur n'a pas de son : j'ai vu la réponse s'afficher, pas entendu.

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
