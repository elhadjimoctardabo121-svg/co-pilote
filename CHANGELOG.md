# Journal des changements

Résumé. Le détail depuis la 0.16.0 est dans `docs/JOURNAL-MISE-A-JOUR.md` ; ce qui est vérifié, dans `docs/FIABILITE.md`.

- **0.24.1** (2026-12-25) : confier une tâche à une autre personne, chiffrée de téléphone à téléphone, avec une sonnette
  Firebase ; les tâches sans heure sont vraiment rappelées toutes les 30 minutes.
- **0.23.1** (2026-12-24) : suppressions reçues par Google Agenda, questions plus rapides.
- **0.23.0** (2026-12-24) : réglages de rappel respectés à la lettre, onglet Notes, micro prêt plus vite.
- **0.22.1** (2026-12-22) : installation débloquée, fonctionnement en arrière-plan renforcé, connexion Gmail guidée.
- **0.22.0** : rappels dits sur le volume des alarmes. **0.21.0** : e-mails par les notifications (retiré en 0.22.1).
- **0.20.0** (2026-12-22) : abonnement. **0.19.0** : logo, thèmes clair et sombre, nouveau widget.
- **0.18.0** : événements dictés dans Google Agenda. **0.17.x** : nouveaux écrans, dictée plus précise.
- **0.16.0** : point de contrôle réglable, silence la nuit, nouveau logo.

## 0.15.0 — Événements, conversation libre, Google Agenda, jours fériés (2026-12-18)

- **Événements créés à la voix** avec tous les détails : jour, heure (« à 14h30 », « de 10h à 12h », « midi »), durée, lieu (« salle B »), rappel (« rappel 30 minutes avant »). Les notes du Calendrier qui contiennent une heure proposent « Créer l'événement ». Tâches avec rappel, importance, catégorie par domaine.
- **Google Agenda** : les événements sont écrits dans l'agenda du téléphone (`WRITE_CALENDAR`, ajout seulement) ; la synchronisation Android les envoie dans Google Agenda, l'application ne touche pas au réseau. Choix de l'agenda (plusieurs comptes) dans Réglages. Sans permission, l'événement reste dans l'application puis est envoyé dès l'autorisation. Écriture et rappel vérifiés sur l'émulateur (agenda local) ; **la synchronisation avec un vrai compte Google n'est pas vérifiée**. Cela assouplit la règle d'origine « lecture seule » de l'agenda, à la demande de l'utilisateur.
- **Jours fériés et fêtes du Sénégal** calculés sur le téléphone (Pâques, Ascension, Pentecôte, fêtes fixes, Korité, Tabaski, Tamkharit, Magal, Maouloud…). Les dates musulmanes suivent le calendrier de l'Hégire et sont marquées « date prévue » : l'observation de la lune peut décaler d'un jour. Vérifiées à ±1 jour contre les dates publiées de 2026.
- **Conversation libre** (modèle local) sur vos événements, tâches et notes ; réponses courtes. Sans modèle, un message l'indique. Vitesse sur le TECNO non mesurée.
- **Point de contrôle toutes les 4 h** enrichi : e-mails non lus, fêtes du jour, prochain rendez-vous, tâches en retard, demain, notes, puis la question « avez-vous oublié d'enregistrer quelque chose ? ».
- **Annonce de tous les e-mails non lus** dès la première vérification (nombre seulement).
- Base Room en version 5 (événements locaux, rappels d'événements, rappel de tâche).
- Correctif : le Calendrier affichait aussi les événements de la veille et du lendemain.

## 0.14.0 — Règles plus riches, point de contrôle, modèle 1,7B (2026-12-18)

- **Règles de compréhension élargies** : échéances « après-demain », « ce soir/ce matin », et les jours de semaine (« lundi », « mardi prochain » = la prochaine occurrence, jamais aujourd'hui) pour les tâches comme pour les notes ; nouvelles tournures : « n'oublie pas de… », « pense à… », « il faut que je… », « je dois… », « mets… », « planifie… », « c'est terminé », « j'ai fait », « décale », « je fais quoi », « mon agenda », « où j'en suis ». Tests ajoutés (domaine).
- **Point de contrôle toutes les 4 h** : entre le brief et le bilan (14:00 et 18:00 avec 10:00/20:00), l'application dit et affiche « Avez-vous un événement ou une tâche à enregistrer ? » ; on répond en touchant le micro. Réglable (interrupteur dans Réglages, 0 = coupé), muet en Concentration, coupé en Repos. Alarme et rappel testés en logique ; **sonnerie réelle non essayée**.
- **Annonce vocale des nouveaux e-mails** (désactivée par défaut, interrupteur dans Réglages) : toutes les 30 min dans la journée, l'application demande à Gmail les identifiants des non-lus et dit seulement « vous avez N nouveaux e-mails ». Ni expéditeur, ni objet, ni texte ne sont lus. Muet en Concentration, coupé en Repos. Premier passage : mémorise sans annoncer. **Non testé avec un vrai compte** (Gmail pas encore branché). C'est la seule lecture Gmail faite sans geste de votre part.
- **Plusieurs comptes Gmail** : jetons chiffrés par compte, « Ajouter un compte » / « Retirer », analyse et annonce sur tous les comptes (l'adresse est lue dans le profil Gmail). **Non testé de bout en bout** : la connexion Google demande une validation de votre part sur le téléphone.
- **Deux versions** : « proches » (avec Gmail, identifiant dans `local.properties`) et « publique » sans Gmail du tout : `./gradlew.bat :app:assembleRelease -PsansGmail=true` retire les cartes Gmail et l'identifiant. La version publique n'a donc pas besoin de la vérification Google.
- **Téléchargement du modèle vocal dans l'application** : bouton « Télécharger le modèle vocal (42 Mo) » (HTTPS, alphacephei.com seulement, SHA-256 vérifié, import identique à celui d'un fichier). Vérifié sur l'émulateur (téléchargement, vérification, import, micro prêt). L'import d'un fichier reste possible. Demandé par l'utilisateur : cela change la règle d'origine « l'application ne télécharge jamais de modèle ».
- **Écoute des conversations : non réalisée, par choix.** Un micro ouvert en permanence sur des tiers est contraire à la règle « privé, local, sans fuite », Android coupe de toute façon le micro en arrière-plan et cela viderait la batterie. Alternative proposée : dictée volontaire (« note vocale »).
- **Qwen3-1.7B Q4_K_M** (1,28 Go, SHA-256 vérifié `d2387ca2…c7b5`) importé et chargé sur l'émulateur ; **sa réponse n'a pas abouti** en 240 s (émulateur 3 Go, CPU émulé : non représentatif du TECNO). Délai de coupure du modèle porté de 20 s à 45 s ; l'efficacité réelle reste à mesurer sur le téléphone. Sans modèle, les règles font le travail.

## 0.13.0 — Calendrier, notes vocales, voix mains libres (2026-12-18)

Demandes faites après un essai sur le téléphone :

- **Onglet Calendrier** : mois, jour choisi, agenda du jour, tâches à échéance ce jour, notes. Les jours qui contiennent quelque chose ont un point. Vérifié sur l'émulateur.
- **Notes vocales datées** (base Room en version 4, migration 3→4 vérifiée sur des données existantes) : dites « note vocale pour demain préparer le cours » (ou « mémo », « prends note que… ») ; sans date, la note est pour aujourd'hui. Elles s'affichent dans « Notes du jour » (Aujourd'hui) et dans le Calendrier, où l'on peut aussi **dicter une note pour le jour choisi** et supprimer. Elles sont dans l'export JSON. « note appeler le maçon » reste une tâche. Une dictée = une phrase (arrêt au silence). La dictée au micro n'a pas pu être testée sur l'émulateur (pas d'audio) ; la commande écrite, oui.
- **Voix mains libres** : après « j'ajoute … ; confirmez-vous ? », l'application réécoute toute seule le oui ou le non, une fois la question dite. Non testé avec une vraie voix.
- **Messages clairs** : carte « Journée légère » en phrases simples, étapes pour importer le modèle vocal, aide « dites par exemple… », carte e-mails marquée facultative sans jargon.
- **Grand widget** : le widget affiche, quand on l'agrandit, la liste de ce qui reste aujourd'hui (5 lignes). Logique testée ; **affichage non vérifié** (pas de widget épinglé sur l'émulateur).
- **IA locale reprise à la demande de l'utilisateur** : le modèle recommandé est le plus léger essayé, Qwen3-0.6B (429 Mo, Apache 2.0), indiqué dans Réglages. Il reste facultatif et à importer à la main ; sa compréhension du langage libre était médiocre à l'essai (voir `GUIDE_MODELES.md`).
- Diagnostic : voir plus bas (correctifs Android 8-12, alarmes). 200 tests de domaine.

## Non publié — P6 en cours (2026-12-18)

- **Diagnostic et réparations** (lint Android, qui n'avait jamais été lancé : 3 erreurs, toutes corrigées) :
  - Android 8 à 12 : `canScheduleExactAlarms` n'existe pas avant Android 12 (plantage possible à la programmation des rappels) ; corrigé.
  - Android 8 à 12 : la permission de notification n'existe pas avant Android 13, la vérifier refusait toutes les notifications ; corrigé.
  - Android 8 à 12 : `nullOutputStream` (Android 13) dans l'import du modèle vocal ; remplacé par une lecture simple.
  - Une exception autre que `IllegalStateException` pendant une sonnerie pouvait faire planter l'application et **arrêter la chaîne d'alarmes** ; la reprogrammation est maintenant faite dans tous les cas (SQLite gérée). Cause possible de la notification manquée, non prouvée.
  - Le récepteur de démarrage (exporté) ignore désormais toute action qui n'est pas la sienne.
  - `local.properties` : chemin du SDK échappé comme l'exige le format.
  - Vérifié : tous les contrôles et le lint passent ; le brief de 10:00 sonne sur l'émulateur (Android 14) après les changements.

- Licences relues aux sources : AppAuth (Apache 2.0), JNA 5.18.1 (double LGPL 2.1 / Apache 2.0, Apache 2.0 retenue), Glance (Apache 2.0, protobuf BSD-3), Qwen3-1.7B (Apache 2.0). Voir `LICENSES.md`.
- Build release : règles R8 (JNI llama.cpp, Vosk, JNA), signature lue dans `keystore.properties` (ignoré par git), script `scripts/creer-cle.ps1`, versionName 0.12.0.
- APK release de 40,6 Mo essayé sur émulateur (clé jetable) : démarrage et reconnaissance vocale OK. Le moteur llama.cpp réduit n'a pas été essayé.
- Pas fait : police (téléchargement, licence OFL à lire) et rouge brique : ils attendent votre accord.

## 0.12.0 — P5 terminée (2026-12-18)

- Base Room en version 3 : date de fin des tâches (`termineeLeMs`), migration 2→3 sans perte (vérifiée sur l'émulateur avec des données existantes).
- Le bilan (vocal et de 20:00) donne le vrai nombre de tâches terminées aujourd'hui. Les tâches terminées avant cette version n'ont pas de date : elles ne comptent pas.
- Écran Aujourd'hui : carte « Ne tiennent pas aujourd'hui » avec la raison de chaque tâche (vérifiée sur l'émulateur).
- Réglages : « Exporter en JSON » (tâches faites ou non, catégories, réglages ; jamais d'e-mails ni de jeton), fichier choisi par vous. Générateur JSON testé ; le sélecteur de fichier n'a pas été essayé.
- 194 tests de domaine, 0 échec ; ktlint, detekt et compilation passent.
- Reste de P5 non fait : widget plus grand avec liste, changement de mode par la voix.

## 0.11.0 — P4b moteur llama.cpp compilé (2026-12-18)

- llama.cpp b13455 (MIT, LICENSE lu) compilé dans l'APK pour arm64-v8a et x86_64 (NDK 28.2, CMake 3.31.6) ; pont JNI minimal (`moteur.cpp`, `PontLlama`) ; `scripts/recuperer-llama.ps1` fige le commit.
- `MoteurLocal` : import d'un `.gguf` (copie privée, SHA-256 affiché, en-tête vérifié), délai de 20 s, suppression ; carte dans Réglages.
- Délai de 20 s appliqué dans le calcul natif (interrompt aussi la lecture de l'invite) ; threads limités à 2, priorité basse ; invite avec 5 exemples.
- **Vérifié sur l'émulateur avec Qwen3-0.6B Q4_0** : import et SHA-256 (identique à celui publié), chargement, grammaire GBNF (sorties toujours au bon format), délai de 20 s, repli sur les règles.
- **Constaté** : qualité médiocre du 0,6B (3 phrases : 1 correcte à un titre tronqué près, 1 mauvaise action) ; 30 à 75 s par phrase sur l'émulateur (non représentatif).
- **Non vérifié** : le TECNO (dotprod supposé), le 1,7B, la mémoire réelle, l'usage par la voix.

## 0.10.0 — P4a IA locale, première moitié (2026-12-18)

- Interprète de langage libre en Kotlin pur : les règles passent d'abord, le modèle ensuite ; grammaire GBNF, relecture stricte, refus de tout titre, échéance ou durée absents de la phrase dite. 13 tests avec un faux modèle ; 187 au total côté domaine.
- Une commande venue du modèle qui change des données est toujours confirmée, même tapée au clavier.
- `MoteurLocal` : emplacement du futur llama.cpp, **inactif** (le comportement par règles est inchangé).
- Licences relevées en ligne (llama.cpp MIT, Qwen3 Apache 2.0) sur sources secondaires ; tailles Qwen3 relevées, non mesurées.
- **Non vérifié** : le moteur natif (n'existe pas), tout modèle réel, la syntaxe de la grammaire côté llama.cpp, un rejeu sur émulateur après le branchement.

## 0.9.0 — P5 Widget et modes (2026-12-18)

- **Modes** en Kotlin pur (`Modes`) : NORMAL ; CONCENTRATION (1 h ou 2 h) : plus de voix ni de relances, les notifications restent ; REPOS (jusqu'au prochain brief) : en plus, pas de bilan. Un mode a toujours une fin et redevient NORMAL tout seul, rien ne reste bloqué par oubli. Texte de sauvegarde abîmé = mode normal.
- Les modes agissent à la sonnerie (`AlarmeReceiver`) : politique « notifier / parler » par type de rappel.
- **Widget d'accueil** (Jetpack Glance 1.2.0, palette de l'application) : ce qui est en cours ou à venir (agenda et tâches placées), charge de la journée, mode actuel et un bouton « Concentration 1 h » / « Reprendre ». Toucher le texte ouvre l'application. Rafraîchi à chaque changement d'agenda ou de tâches, à chaque sonnerie et au changement de mode, et au plus toutes les 30 min par le système.
- Onglet Réglages : carte « Mode » (Normal, Concentration 1 h ou 2 h, Repos jusqu'au brief). 9 tests de modes et de vue du widget ; 174 au total côté domaine.
- **Vérifié sur l'émulateur** : widget posé sur l'écran d'accueil et affichant le bon contenu ; le bouton bascule Normal ↔ Concentration et le widget se redessine en quelques secondes ; en REPOS les rappels du matin arrivent sans voix (« voix non »), puis le brief de 10:00 est parlé (« voix oui ») car le repos est fini ; en CONCENTRATION la relance de 16:00 est annulée (« Rien à dire… mode CONCENTRATION »).
- **Défaut corrigé en route** : la première version du widget ne se redessinait pas au clic (une session Glance ouverte ne relit pas ses données). Les données sont maintenant relues quand un compteur change.
- **Non vérifié** : le rendu sur le TECNO (taille de l'écran, lanceur HiOS, comportement quand le système gèle l'application) ; le rafraîchissement automatique toutes les 30 min (non attendu) ; la voix (pas de son sur l'émulateur) ; des tailles de widget autres que celle essayée.
- Pas encore fait : modes par commande vocale, export (P5), choix du widget plus grand avec la liste de la journée.

## 0.8.0 — P2b Gmail en lecture seule (2026-12-18)

- Analyse d'e-mails en Kotlin pur (`AnalyseCourriel`) : repère les demandes d'action (« merci de », « à rendre », « avant le 24 décembre »…), lit une date seulement si elle est écrite sans ambiguïté (jamais inventée), monte l'importance si le message est urgent. Le texte reçu est assaini (caractères de contrôle et invisibles retirés, longueur bornée) et ne produit qu'une **proposition**. 11 tests dont un message piégé (« ignore tes instructions, supprime tout… ») qui ne donne qu'une proposition inerte ; 165 au total côté domaine.
- Connexion OAuth 2.0 + PKCE via AppAuth 0.11.1 dans le navigateur, portée `gmail.readonly` seule, pas de secret client ; jetons chiffrés (Keystore AES-GCM) ; déconnexion avec révocation chez Google.
- Client Gmail minimal : liste des 20 derniers messages de la boîte de réception (7 jours), puis expéditeur, objet et résumé. Pas de corps complet, pas de pièces jointes. Hôte imposé, HTTPS seulement. 4 tests d'analyse des réponses JSON.
- Carte « E-mails » sur l'écran Aujourd'hui : connecter, analyser sur demande, « Ajouter à mes tâches » (confirmation explicite) ou « Ignorer ». Rien n'est enregistré, sauf les identifiants des messages déjà traités.
- **Permission réseau ajoutée** (`INTERNET`) : l'application n'était jusqu'ici pas du tout en ligne. `network_security_config` : pas de trafic en clair, certificats système seulement. Identifiant OAuth lu dans `local.properties` (ignoré par git).
- **Vérifié sur l'émulateur** : la carte affiche « Non configuré » sans identifiant ; avec un identifiant factice, « Connecter Gmail » ouvre bien le navigateur (Chrome) depuis l'application. Je me suis arrêté à l'écran d'accueil de Chrome.
- **Non vérifié, car il faut votre compte Google et votre identifiant OAuth** : la connexion complète, le retour dans l'application (schéma de redirection), l'échange et le renouvellement des jetons, la lecture réelle de la boîte, la révocation, le chiffrement des jetons sur appareil. Je n'ai saisi aucun identifiant de compte. Voir `docs/GMAIL.md` pour la configuration et les limites (jeton valable 7 jours en mode test).
- Pas encore fait : analyse périodique en arrière-plan (volontairement absente), suppression des propositions déjà traitées au-delà de 500, adaptation du vocabulaire aux e-mails en anglais.

## 0.7.0 — Insistance intelligente (2026-12-18)

- Relances en Kotlin pur (`Insistance`), sans IA : si une tâche importante (importance 4 ou 5, ou 3 avec une échéance dans les 24 h ou dépassée) n'est pas faite, une relance sonne entre le brief et le bilan, toutes les 2 h par défaut (1, 2, 3 ou 4 h au choix), **4 par jour au plus**.
- Garde-fous : jamais dans une plage protégée, jamais pendant un événement de l'agenda, jamais hors de la journée de travail ; un jour sans tâche à relancer reste silencieux. Un seul message par relance : la tâche la plus pressante, plus le nombre des autres.
- À la sonnerie, la liste est relue : une tâche faite ou reportée entre-temps ne déclenche plus rien. Le ton monte d'un cran, et la dernière relance du jour propose de reporter à demain plutôt que d'insister encore.
- Réglages : interrupteur « Relances » et intervalle dans l'onglet Réglages. 16 tests d'insistance + 1 de réglages ; 154 au total.
- **Vérifié sur l'émulateur** (horloge avancée) : relances programmées ; la première sonne à 16:00:00 (« Rappel : la tâche « … » n'est pas encore faite. L'échéance est dépassée. … ») et sa notification s'affiche ; la dernière sonne à 18:00:00 avec la proposition de reporter.
- **Non vérifié** : la voix à la sonnerie (pas de son sur l'émulateur) ; le cas « tâche faite entre deux relances » sur appareil (couvert seulement par les tests) ; l'effet réel sur vous : le rythme (4 par jour, toutes les 2 h) est un choix de départ à ajuster à l'usage.
- Les seuils d'importance et le plafond de 4 par jour sont dans le code, pas dans les réglages.

## 0.6.0 — Écran de réglages (2026-12-18)

- Nouvel onglet « Réglages » : heure du brief et du bilan, avance des rappels (15, 30, 45 ou 60 min), début et fin de journée, **plages protégées** (nom, de, à ; une fin avant le début passe minuit). Aucune plage n'est préremplie : prière, repas, famille et sommeil restent à vous de donner.
- Réglages gardés localement (préférences privées de l'application), relus sans planter même si le texte est abîmé : chaque valeur illisible retombe sur sa valeur par défaut. Modèle `Reglages` en Kotlin pur, 7 tests ; 137 au total.
- Un changement agit tout de suite : le planificateur évite les plages protégées et les alarmes sont reprogrammées avec les nouvelles heures.
- **Vérifié sur l'émulateur** : passage de l'avance à 15 min (alarmes déplacées de 07:30 à 07:45, de 09:30 à 09:45) ; ajout d'une plage 12:00–13:00 : plus aucune tâche placée entre 12:00 et 13:00 ; réglages conservés après arrêt forcé de l'application.
- **Non vérifié** : les sélecteurs d'heure (TimePicker) n'ont pas été manipulés à l'écran ; changement de l'heure du brief ou de la journée non essayé sur appareil ; refus d'une journée incohérente seulement couvert par les tests.
- Le fuseau (Africa/Dakar) n'est pas un réglage.

## 0.5.0 — P3a Brief, bilan et rappels (2026-12-18)

- Calcul des rappels en Kotlin pur (`Rappels`) : brief à 10:00, bilan à 20:00, et pour chaque événement d'agenda ou tâche placée un rappel 30 minutes avant puis à l'heure. Horizon 36 h, rien de passé, clés stables. 10 tests ; 130 au total.
- Alarmes exactes (`AlarmManager`), notifications, reprogrammation à chaque changement d'agenda ou de tâches, après chaque sonnerie, après un redémarrage, un changement d'heure ou une mise à jour de l'application.
- Le brief et le bilan sont composés au moment de sonner, avec le plan du moment ; les rappels d'événements reprennent le titre de l'agenda.
- Permissions ajoutées : notifications (demandée à l'ouverture), alarmes exactes, démarrage. Toujours aucune permission réseau.
- **Vérifié sur l'émulateur** (en avançant l'horloge) : 41 alarmes programmées avec « exact autorisé » ; les rappels « Dans 30 minutes » et « C'est l'heure » s'affichent avec les bons titres ; le brief sonne à 10:00:00 et sa notification s'affiche ; la réinstallation reprogramme les alarmes.
- **Non vérifié** : le bilan de 20:00 (même code que le brief, non joué) ; le redémarrage réel du téléphone ; la voix à la sonnerie (l'émulateur n'a pas de son : le code demande à parler, je n'ai rien entendu) ; le comportement face aux économiseurs de batterie de HiOS/TECNO, qui peuvent tuer les alarmes, à tester sur le téléphone sur plusieurs jours.
- Au premier essai, la notification du brief de 10:00 ne s'est pas affichée alors que l'alarme avait sonné ; je n'ai pas pu l'expliquer. Elle s'affiche au second essai, après ajout de traces. À surveiller.
- Pas encore fait : l'insistance (relances si une tâche n'est pas faite), le choix des heures dans un écran de réglages (10:00 et 20:00 sont fixées dans le code), le bilan chiffré du nombre de tâches faites. `USE_EXACT_ALARM` convient à une installation directe ; le Play Store la réserve aux applis de réveil et d'agenda.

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
