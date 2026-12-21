# Fiabilité : ce qui est vérifié, ce qui ne l'est pas

Règle du projet : ne jamais dire qu'une chose marche sans l'avoir exécutée, ne jamais simuler une fonction, dire « je ne
sais pas » plutôt qu'inventer une date ou un montant. Ce document applique cette règle à l'application elle-même.
État au 2026-12-18, version 0.9.0.

## 1. Contrôles automatiques (relancer avec `.\verifier.ps1`)

| Contrôle | Résultat | Remarque |
|---|---|---|
| ktlint (style) | passe | |
| detekt (analyse statique) | passe | version alpha de l'outil, développement seulement |
| Tests `:core:domain` | **194 tests, 0 échec** | planificateur, priorités, rappels, relances, voix, modes, réglages, e-mails, interprète de langage libre, export JSON |
| Tests `:app` | 4 tests, 0 échec | lecture des réponses JSON de Gmail |
| Tests `:core:ui` | 1 test, 0 échec | contraste ≥ 4,5:1 de chaque paire fond / texte |
| Tests `:core:data` | **aucun** | la base Room et les dépôts ne sont couverts que par l'essai à la main sur émulateur |
| Compilation debug | passe | |

Les tests couvrent la **logique**. Ils ne couvrent ni l'écran, ni les alarmes réelles, ni le réseau.

## 2. Essayé à la main sur l'émulateur (Android 14, profil TECNO CAMON 40 PRO)

| Fonction | Ce qui a été vu |
|---|---|
| Agenda et tâches | lecture d'un agenda fictif, tâches placées dans les créneaux libres, plage protégée respectée |
| Voix qui parle | la commande est comprise et la phrase composée ; **aucun son entendu** (l'émulateur n'en a pas) |
| Voix qui écoute | modèle importé avec empreinte vérifiée, chargé en ~3 s, l'écoute démarre ; **aucune phrase reconnue** (pas de micro) |
| Brief, bilan, rappels | alarmes exactes posées, rappels « dans 15 min » et « c'est l'heure » affichés avec les bons titres, brief à 10:00:00 ; en avançant l'horloge |
| Réglages | avance des rappels (alarmes déplacées), plage protégée, conservation après arrêt forcé |
| Relances | relance de 16:00 et dernière relance de 18:00 sonnées et affichées |
| Modes | Repos : rappels sans voix, brief parlé quand le repos finit ; Concentration : relance annulée |
| Widget | posé sur l'écran d'accueil, bouton Normal / Concentration, redessiné en quelques secondes |
| Gmail | « Non configuré » sans identifiant ; avec un identifiant factice, le navigateur s'ouvre |

## 3. Jamais vérifié

Ces points demandent le vrai téléphone, votre compte ou du temps :

- **Reconnaissance vocale réelle** : précision avec votre accent, bruit, temps de chargement sur 4 Go.
- **Voix de synthèse** : qualité, volume, présence de la voix française hors ligne sur votre téléphone.
- **Alarmes sur plusieurs jours** : HiOS (TECNO) peut tuer les applications en arrière-plan et retarder ou supprimer des alarmes.
  Il faudra autoriser l'application dans les réglages de batterie et observer 24 à 72 heures.
- **Redémarrage réel** du téléphone (la reprogrammation après redémarrage n'a été essayée qu'en réinstallant l'application).
- **Bilan de 20:00** : même code que le brief, jamais joué.
- **Agenda réel** : seul un agenda fictif a été lu.
- **Gmail de bout en bout** : connexion, retour dans l'application, renouvellement des jetons, lecture, révocation,
  chiffrement des jetons sur appareil. Demande votre compte Google et votre identifiant OAuth.
- **Sélecteurs d'heure** des réglages manipulés à la main ; changement de l'heure du brief sur appareil.
- **Rafraîchissement automatique du widget** (30 min) et tailles de widget autres que l'unique essayée.
- **Migration de la base** de la version 1 à la version 2 sur un appareil qui avait déjà des données.
- **Modèle de langage** : essayé uniquement sur l'émulateur, avec Qwen3-0.6B Q4_0 (chargement, grammaire, délai de 20 s vérifiés ; qualité médiocre, 3 phrases essayées ; vitesse inutilisable à juger sur l'émulateur). Jamais essayé sur le TECNO (compilé arm64 avec `dotprod`, supposé compatible), jamais avec le 1,7B, jamais par la voix. La logique autour (grammaire, relecture stricte) est testée avec un faux modèle, jamais avec un vrai ; la grammaire GBNF n'a jamais été chargée par llama.cpp, sa syntaxe n'est donc pas validée.
- **Branchement de l'interprète dans l'écran** (commande tapée ou dite) : compile et passe l'analyse, mais n'a pas été rejoué sur l'émulateur après ce changement.

## 4. Limites connues

- **Une notification de brief a manqué une fois** (premier essai de 10:00 : l'alarme avait sonné, la notification non).
  Je n'ai pas pu l'expliquer ; elle est apparue au second essai, après ajout de traces. À surveiller.
- **Le bilan du soir compte les tâches terminées depuis la version 0.12.0** (date de fin enregistrée, base en version 3). Les tâches
  terminées avant n'ont pas de date et ne comptent pas. Vérifié : migration 2→3 sur l'émulateur avec des données existantes, date de fin
  écrite au clic sur « Fait ». **Non vérifié : la phrase du bilan lue à voix haute avec le chiffre sur l'écran** (testée seulement en tests unitaires du brief).
- **L'export JSON** est testé en Kotlin pur (échappement, tâches vides, titres piégés). **Non vérifié sur l'émulateur : le sélecteur de fichier système** (boîte « Enregistrer sous »).
- **Une tâche sans échéance n'est jamais « en retard »** ; elle n'est relancée que si son importance est 4 ou 5.
- **Pas de choix d'agenda** : tous les agendas lisibles du téléphone sont pris ; il n'y a pas encore de choix.
- **Les e-mails** : seuls les 20 derniers de la boîte de réception (7 jours) sont lus, l'analyse repose sur des mots-clés
  français, un e-mail en anglais sera mal lu. Une date n'est donnée que si elle est écrite clairement ; sinon, aucune.
- **Les relances** sont plafonnées à 4 par jour et supprimées pendant une plage protégée ou un rendez-vous.
- **Gmail en mode test chez Google** : le jeton expire au bout de 7 jours (règle relevée sur des sources secondaires, à confirmer).
- **Le fuseau est fixe** (Africa/Dakar, UTC+0) ; un voyage ne le change pas.
- **Les alarmes exactes** reposent sur `USE_EXACT_ALARM`, acceptée en installation directe, pas pour une publication Play Store.
- **Les tests de l'interface** n'existent pas : un écran peut casser sans qu'aucun test ne le dise.

## 5. Ce que fait le planificateur, et ce qu'il ne fait pas

- Même entrée, même sortie : pas d'aléatoire, pas d'IA. Il place les tâches dans les créneaux libres (hors plages protégées
  et événements), garde un tampon de 15 %, met les tâches exigeantes le matin, et signale la surcharge.
- Il ne devine pas vos plages protégées, ne choisit pas pour vous quoi abandonner, et ne déplace rien sans le dire.
- Une tâche qui ne tient pas est comptée comme « non placée » et annoncée dans le brief du matin. L'écran Aujourd'hui en affiche la liste avec la raison (plus de place, trop longue, bloquée par une dépendance) : vérifié sur l'émulateur avec une tâche de 8 h.

## 5 ter. Lint Android

`:app:lintDebug` passe sans erreur (il en trouvait 3 le 2026-12-18, corrigées). Il reste des avertissements sans gravité : style KTX,
ressources `aujourdhui_*` inutilisées, dossier `mipmap-anydpi-v26` inutile. **Aucun test n'a été fait sur Android 8 à 12** (seulement
Android 14 sur émulateur et Android 15 attendu sur le TECNO) : les correctifs de compatibilité sont justifiés par le lint, pas exercés.

## 5 bis. APK de diffusion (essai du 2026-12-18)

- Construit avec R8 (réduction et obfuscation) : 40,6 Mo, arm64-v8a et x86_64, `versionName` 0.12.0.
- Installé sur l'émulateur, signé avec une **clé jetable** (la vraie clé est à créer par vous) : démarrage sans plantage, base, agenda,
  import du modèle vocal et **reconnaissance vocale démarrée (« J'écoute… »)**, donc les règles R8 pour Vosk et JNA suffisent.
- **Non essayé en version réduite** : le moteur llama.cpp (règle de conservation du pont JNI écrite, pas exercée), Gmail, le widget.
- La signature avec votre clé n'a pas été faite ici : la clé n'existe pas encore.

## 6. Permissions et réseau

| Permission | Pourquoi | Quand |
|---|---|---|
| `READ_CALENDAR` | lire l'agenda du téléphone | demandée avec explication |
| `WRITE_CALENDAR` | **ajouter** les événements créés à la voix dans l'agenda du téléphone (donc Google Agenda, via la synchronisation du téléphone) ; n'efface ni ne modifie rien | demandée avec explication ; sans elle, les événements restent dans l'application |
| `RECORD_AUDIO` | écouter une commande | au premier appui sur le micro ; le son n'est ni enregistré ni envoyé |
| `POST_NOTIFICATIONS` | afficher brief, bilan, rappels, relances | à l'ouverture (Android 13 et plus) |
| `USE_EXACT_ALARM`, `SCHEDULE_EXACT_ALARM` (Android 12 et moins) | sonner à l'heure exacte | automatique / réglage système |
| `RECEIVE_BOOT_COMPLETED` | reprogrammer après un redémarrage | automatique |
| `INTERNET` | lire Gmail, **seulement** si vous l'avez configuré et lancé | à la demande |

- Trafic en clair interdit ; certificats du système seulement. Les seuls serveurs contactés par le code sont
  `accounts.google.com` (dans le navigateur), `oauth2.googleapis.com` et `gmail.googleapis.com`.
- Android ne permet pas d'interdire d'autres domaines par configuration : cette limite est aussi imposée dans le code.
- Aucune statistique, aucune publicité, aucun compte, aucune sauvegarde cloud (`allowBackup=false`).
- Les e-mails ne sont pas enregistrés ; seuls les identifiants des messages déjà traités sont retenus.
- Les jetons Gmail sont chiffrés (Keystore) ; la déconnexion les révoque chez Google puis les efface.
- Le texte venu de l'extérieur (e-mail) est nettoyé, ne peut produire qu'une **proposition**, et rien n'est créé sans un clic.
  Un test couvre un message qui tente de donner des ordres.

## 7. Ce que l'application ne fait pas, volontairement

Aucune fonction médicale ni bancaire. Aucune lecture de messages autres que Gmail. Aucune écriture ni suppression dans
Gmail. Aucune action sur le téléphone en dehors de ses propres tâches, alarmes et notifications.
