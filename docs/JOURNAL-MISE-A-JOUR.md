# Journal de la mise à jour « secrétaire numérique » (version 0.16.0)

Point de départ : version 0.15.0, installée sur les deux téléphones de test (commit c31b6b2).
Ce journal note, phase par phase, ce qui a été fait, les choix faits sans vous poser la question
(l'option la plus simple) et les points à confirmer.

## Phase 1 — Rappel réglable et logo

### Fait
- **Point de contrôle à 3 h par défaut**, réglable dans Réglages → Point de contrôle :
  coupé, 1 h, 2 h, 3 h (conseillé), 4 h ou personnalisé (5 à 12 h).
- **Heures de silence la nuit** (par défaut 22 h → 6 h), réglables : ni point de contrôle, ni relance,
  ni annonce d'e-mails pendant ces heures. Les rappels propres à chaque rendez-vous ou tâche
  (« 30 minutes avant », « à l'heure ») ne dépendent pas de ce réglage et sonnent toujours.
- **Reprogrammation automatique et silencieuse** de toutes les alarmes, sans rien demander :
  redémarrage du téléphone (y compris le « redémarrage rapide » Tecno, Infinix, Xiaomi, HTC),
  mise à jour de l'application, changement d'heure ou de fuseau, autorisation d'alarme exacte rendue
  (Android 12+). Les alarmes sont aussi recalculées à chaque ouverture et après chaque sonnerie.
- **Logo** : main humaine portant une montre, l'index tendu, dans un cercle beige sur fond bleu nuit,
  **rond** (aucun coin carré). Réalisé avec Canva, choisi et validé par vous
  (`design/logo/canva/choisi.png` pour l'original, `logo-circulaire-1024.png` pour la version finale ;
  les propositions écartées sont dans le même dossier).
  Détourage repris : le cercle de l'image Canva était décentré, il a été recentré et l'anneau beige
  redessiné pour un bord net et régulier.
  Icône adaptative Android : disque de 70 dp sur fond transparent, entier sous tous les masques
  (rond, carré, arrondi) ; icône monochrome pour les icônes thématiques Android 13+ ;
  image 512 × 512 aux coins transparents pour le Play Store : `design/logo/icone-playstore-512.png`.

### Choix faits
- Main humaine (et non robotique) et rendu Canva, à votre demande : les trois variantes SVG dessinées
  à la main ont été abandonnées. Le logo choisi est une image (PNG), pas un SVG : l'icône Android
  utilise donc des images aux 5 densités au lieu d'un dessin vectoriel.
- 3 couleurs : bleu nuit, beige, blanc ; une seule aiguille.
- Migration : les téléphones qui avaient 2 h (réglé automatiquement par la version 0.15) passent à
  3 h, une seule fois ; tout autre choix est conservé.

### À confirmer
- Le logo vient de la génération d'images de Canva (crédits de votre compte : quota atteint après
  6 propositions). Pour un SVG vectoriel net à toutes les tailles, il faudrait le redessiner dans
  l'éditeur Canva (ou chez un graphiste) à partir de cette image.
- Les heures de silence par défaut (22 h → 6 h).

## Phase 2 — Assistant de démarrage et installation

### Fait
- **Assistant d'autorisations** : un seul écran, montré une fois au premier lancement (et une fois après
  cette mise à jour), fermé d'un geste (« Fermer » ou retour), consultable ensuite dans
  Réglages → Autorisations du téléphone. Il détecte la marque (Tecno/Infinix/itel, Xiaomi/Redmi/Poco,
  Samsung, Oppo/Realme/OnePlus, Vivo, Huawei/Honor) et ne montre que ce qui la concerne :
  notifications (Android 13+), alarmes à l'heure exacte, dispense d'économie de batterie, et le
  démarrage automatique propre à la marque (repli sur la fiche de l'application si l'écran n'existe pas).
- « ✓ Accordé » n'est affiché que pour ce qu'Android confirme (relu à chaque retour des réglages).
  Le démarrage automatique n'est lisible par aucune application : il n'est jamais affiché comme
  configuré, seulement « Indiqué comme fait par vous ».
- **Bandeau discret** sur Aujourd'hui, relu à chaque ouverture : il n'apparaît que si une autorisation
  a été retirée, avec un bouton « Corriger » qui rouvre l'assistant.
- **Guide d'installation d'une page** : `docs/GUIDE-INSTALLATION.md`.

### Choix faits
- L'ancienne carte « Rappels application fermée » et la demande de notifications au lancement sont
  remplacées par l'assistant et le bandeau (même fonction, regroupée). Un « C'est fait » donné sur
  l'ancienne carte HiOS est repris.
- Aucune autorisation nouvelle ; tout fonctionne sans mode développeur.

### À compléter
- Les 3 captures du guide (`docs/captures/`) seront prises à la fin, avec l'APK final signé.

## Phase 3 — Carte défilante et aide par IA

### Fait
- **Banque de questions** importée telle quelle : 2 100 questions, 14 secteurs, 15 catégories de 10,
  dans un fichier local (`core/domain/src/main/resources/banque/questions.tsv` : id, secteur, catégorie,
  question), lu sans réseau. Un test vérifie le compte exact.
- **Toutes les questions reçoivent une réponse, quel que soit le secteur** (votre demande) : avant, 56
  seulement étaient comprises. Toute question que les règles précises ne reconnaissent pas est désormais
  cherchée par ses mots dans l'agenda, les tâches et les notes, sur la période dite (aujourd'hui, demain,
  cette semaine, ce mois-ci) ou, à défaut, du mois passé aux deux mois à venir. Si rien n'est noté,
  CO-PILOTE le dit et propose de l'enregistrer. Un test fait passer les 2 100 questions : aucune ne reste
  sans réponse et aucune ne modifie vos données.
- **Carte défilante** sous « Touchez le micro et parlez » : 3 questions du secteur choisi, renouvelées
  chaque jour (de 3 catégories différentes), qui défilent seules ; toucher une question la pose comme
  si elle était dite. Le secteur se choisit dans la carte elle-même au premier usage, puis se change
  dans Réglages → Questions du jour.
- **« Ma journée »** : le bouton a quitté la carte vocale d'Aujourd'hui et se trouve en haut de
  l'onglet Calendrier (même réponse, lue à voix haute). La commande vocale « ma journée » reste.
- **Commande « aide » par IA** : la requête ne contient que la question, la liste réelle des fonctions
  et les catégories de la banque (jamais l'agenda, les tâches, les notes ou les e-mails ; test à
  l'appui). Réponse gardée une fois par version et par langue. Sans réseau, sans relais ou hors quota :
  le texte d'aide fixe. Délai 6 s.
- **Relais** (`relais/worker.js`, Cloudflare Worker) : la clé n'est que sur le relais. Fournisseur
  principal Workers AI (modèle ouvert Llama 3.1 8B, quota gratuit, sans clé), repli Groq (clé en
  secret du Worker). Limite : 20 appels par appareil et par jour (identifiant tiré au hasard à
  l'installation, rien de personnel). Mistral n'est pas utilisé.

### Choix faits
- Quand le modèle de langage local (facultatif) est installé, les questions libres lui restent confiées
  comme avant ; la recherche par mots-clés prend le relais sans lui ou s'il ne sait pas.
- Le relais n'est pas déployé : il faut votre compte Cloudflare (voir `relais/wrangler.toml`).
  Tant que l'adresse n'est pas renseignée (`aide.relais` dans local.properties), l'aide fixe est utilisée.

### À confirmer
- Supprimer définitivement le bouton « Ma journée » de l'écran Aujourd'hui (il est aujourd'hui déplacé,
  pas supprimé) ?
- Déployer le relais avec votre compte Cloudflare.

## Phase 4 — Agenda et tâches modifiables

### Fait
- **Rendez-vous** (onglet Calendrier) : toucher un rendez-vous ouvre sa fiche ; on change le titre, la
  date, l'heure de début et de fin, ou on le supprime. Fonctionne pour tout l'agenda du téléphone
  (comptes Google compris : le téléphone reporte le changement) et pour les rendez-vous créés dans
  CO-PILOTE. Agenda en lecture seule et jours fériés : la fiche explique pourquoi on ne peut pas modifier.
- **Rendez-vous répété** : la question « Cet événement » ou « Tous » est posée. « Cet événement » crée
  une exception (comme Google Agenda) ; « Tous » décale toute la série du même écart.
- **Rappels** : chaque changement reprogramme aussitôt les rappels (ceux de l'événement compris).
- **Bouton « Annuler »** pendant 10 secondes après chaque action (rendez-vous et tâches). Une
  suppression annulée recrée le rendez-vous avec son rappel.
- **Tâches** : bouton « Modifier » (titre, échéance date et heure, priorité 1 à 5 dont « urgente »,
  niveau d'effort) ; tri par échéance (par catégorie, comme avant), par priorité, ou « Mon ordre » avec
  glisser-déposer (appui long puis glisser). Les tâches restent sur le téléphone.

### Migration
- Base de données version 5 → 6 : une colonne `ordre` est ajoutée aux tâches (vide au départ). Aucune
  donnée existante n'est modifiée ; les rappels existants sont conservés et reprogrammés.

### Choix faits
- « Urgence » et « priorité » sont la même échelle (1 à 5, 5 = urgente) : c'est celle déjà utilisée par
  la voix (« urgent ») ; « niveau » est le niveau d'effort (élevé, moyen, faible) qui sert au placement.
- Un rendez-vous supprimé puis rétabli reçoit un nouvel identifiant d'agenda (limite d'Android).

## Phase 5 — Comptes Google multiples et enregistreur d'événements

### Fait
- **Mes comptes** (Réglages) : chaque compte Google du téléphone avec sa couleur ; chaque agenda
  s'affiche ou se masque (un agenda masqué ne compte plus dans le plan ni les rappels) ; le bouton rond
  choisit l'agenda par défaut ; bouton « Ajouter un compte Google » (réglages d'Android). Dans le
  Calendrier, chaque rendez-vous porte la couleur de son agenda.
- **Enregistreur d'événements**, en bas de l'écran Aujourd'hui, indépendant du micro de l'assistant :
  « Dicter » ou « Écrire » → analyse sur le téléphone → fiche (titre, date, heure, durée, rappel,
  compte) → **Ajouter / Modifier / Annuler** → écriture dans l'agenda choisi (Google Agenda pour un
  compte Google). « … dans l'agenda travail » choisit l'agenda nommé. Doublon : si un rendez-vous de même
  titre existe le même jour à moins d'une heure, la fiche le signale (« Ajouter quand même »).
- **Un seul gestionnaire de voix** : quand le micro de l'assistant écoute, le bouton « Dicter » de
  l'enregistreur est grisé (« Écoute en cours ») et inversement ; aucun des deux ne coupe l'autre.
- **Hors connexion** : l'événement est écrit dans l'agenda du téléphone, qui l'envoie à Google au retour
  du réseau (file d'attente d'Android). Sans autorisation d'écriture, il reste dans CO-PILOTE et part
  dès qu'elle est donnée (déjà le cas avant).
- **Limite des 100 utilisateurs Google** : message clair si la connexion Gmail échoue.
- **Dossier de validation Google** : `docs/VALIDATION-GOOGLE.md`.

### Choix faits (à noter)
- **Pas d'API Google Agenda ni de nouvelle autorisation Google** : plusieurs comptes Gmail se gèrent
  par les comptes du téléphone, qu'Android synchronise lui-même (incrémental, seulement en ligne,
  Google reste la référence, les changements locaux repartent vers Google). Aucun jeton à stocker pour
  l'agenda ; le seul jeton (Gmail) reste chiffré par une clé du Keystore Android, comme avant.
- Les tâches et activités dictées dans l'enregistreur deviennent des **événements de l'agenda** ; les
  tâches de l'onglet Tâches restent locales (demande de la phase 4).
- **Analyse des dates sur le téléphone uniquement** : l'enregistreur n'envoie jamais la phrase à une
  IA (le recours à l'IA prévu « en secours » n'a pas été nécessaire ; rien à déclarer de plus sur la
  page de confidentialité pour cela).

## Données

### Fait
- **Page « Où vont mes données ? »** (Réglages → Mes données) : ce qui reste sur le téléphone, ce qui va
  chez Google, ce qui va à l'IA (commande « aide » seulement), en mots simples.
- **Exporter mes données** : la carte existante (fichier JSON : tâches, notes, catégories, réglages).
- **Supprimer mes données** (avec confirmation) : retire d'abord l'accès Gmail chez Google (révocation
  de chaque compte), puis efface toutes les données de CO-PILOTE sur le téléphone ; l'application se
  ferme. Les rendez-vous de vos agendas Google ne sont pas touchés.
- Page de confidentialité mise à jour **en local** (`docs/site/confidentialite.html`) : relais d'IA,
  agendas Google, suppression. Publication : à votre accord.

### Choix faits
- **Pas de verrou interne** (votre décision du 21/12/2026) : l'application reste protégée par le seul
  déverrouillage du téléphone. Le code de verrouillage commencé a été retiré.

# Version 0.17.0 — refonte « modèle A » (21/12/2026)

Maquettes validées : https://claude.ai/artifact/5jW9vUrPreZPHPCZBQNBQ1

### Fait
- **Apparence** : toujours en bleu nuit (quel que soit le réglage du téléphone), beige pour l'action
  principale, orangé réservé à l'urgence ; contrastes vérifiés par test.
- **Aujourd'hui** : date en gras et salutation ; cloche « Prochains rappels » ; une seule ligne orangée
  « N points à régler » qui déplie autorisations, agenda, voix, modèle de langage, charge, conseils,
  conflits et tâches non placées ; grande carte beige du prochain rendez-vous ; quatre chiffres
  (rendez-vous, tâches, urgentes, temps libre) qui ouvrent chacun leur liste ; « Ma journée » avec
  lien vers le Calendrier ; notes et e-mails ; carte défilante « Vous pouvez me demander »
  (« Quoi maintenant ? » puis 12 questions du jour, flèches et compteur) ; la carte « Votre
  CO-PILOTE » est supprimée : la réponse apparaît dans une bulle au-dessus de l'enregistreur
  (« Écrire », « Fermer », qui coupe aussi la voix).
- **Tâches** : « + Nouvelle tâche », quatre chiffres (à faire, urgentes, en retard, faites aujourd'hui)
  qui ouvrent leur liste, période (Toutes, Aujourd'hui, Cette semaine, Sans date), tri (Échéance,
  Priorité, Mon ordre avec glisser-déposer), tâches rangées par moment ; chaque carte dit quand elle
  sonnera. Fiche « Nouvelle tâche / Modifier » dans le style de la note : dictée longue, texte,
  échéance, heure, durée, rappel, priorité, effort.
- **Calendrier** : rendez-vous en cartes à la couleur de leur compte ; « + Nouvelle note » : dictée
  longue, texte, jour, « Me la rappeler » (non, à une heure, la veille à 18 h, le jour même à 8 h),
  importance.
- **Réglages** : cinq groupes (Ma journée, Rappels, Comptes et agendas, Voix et IA, Mes données) ;
  chaque ligne ouvre le réglage existant en plein écran, rien n'est perdu.
- **Neutralité** : plus de catégories de tâches (ni attribuées, ni affichées, ni créées sur une
  installation neuve) ; plus de choix de métier.
- **Dictée longue partout** (assistant, enregistreur, fiches) : les pauses ne coupent plus, le texte
  s'ajoute jusqu'à « Terminer », 5 minutes au plus.
- **Modèle vocal français dans l'APK** : installé tout seul au premier lancement, sans internet,
  empreinte vérifiée. Le modèle de langage (1,28 Go) se télécharge depuis l'assistant de démarrage.
- **Rappels** (règle du 21/12/2026) : rendez-vous et tâches à heure fixe : 1 h avant, puis toutes les
  30 min jusqu'à l'heure (ou le rappel choisi) ; **tâches importantes** (priorité haute ou urgente) :
  2 h, 1 h 30, 1 h et 30 min avant, puis à l'heure ; notes : une fois, à l'heure choisie ; rien
  avant, sauf question de l'utilisateur, point de contrôle et relance des tâches sans heure.

### Migration
- Base de données 6 → 7 : heure de rappel et importance des notes. Rien n'est effacé.
- Avance des rendez-vous : 30 min (ancien défaut) → 1 h, une seule fois ; un autre choix est gardé.

### À savoir
- Le fichier du modèle vocal (42 Mo) n'est pas dans git : il faut le placer dans
  `app/src/main/assets/vosk/vosk-model-small-fr-0.22.zip` avant de construire (empreinte SHA-256
  cabf6180…12ad, vérifiée à l'installation).
- Polices : celles du téléphone (pas de téléchargement de police).
- Rappel « Répéter » des notes : non programmé dans cette version.

# Version 0.17.1 — retours après installation (21/12/2026)
- Aujourd'hui : « Nouvel événement » retiré ; « Écrire une commande » devient une carte sous « Vous
  pouvez me demander » ; l'encadré sous « Bonsoir » ouvre « Pour que tout fonctionne » : autorisations,
  démarrage automatique, agenda, micro, voix, modèle de langage, chacun avec son bouton ; quand tout
  va bien, il affiche « Tout est prêt ». Conflits, tâches non placées et charge passent sous la journée.
- Calendrier : en-tête du modèle (mois, flèches), « Ma journée » à côté du jour choisi ; boutons
  « Ajouter une activité », « Dicter », « Dicter une note pour ce jour » et la mention « Agenda non
  autorisé » retirés ; bouton « + Ajouter ce jour-là » en bas (les notes se créent par « + Nouvelle note »).
- Réglages comme la maquette : version en tête, bandeau « Rappels prêts à sonner » (ou ce qui manque),
  groupes Ma journée, Rappels (avant les rendez-vous, point de contrôle, silence la nuit, relances,
  mode secrétaire), Comptes et agendas, Voix et téléphone (modèle vocal, modèle de langage,
  autorisations), Mes données (exporter, où vont mes données, supprimer en orangé).

# Version 0.17.2 — dictée plus précise, e-mails toutes les 15 min (21/12/2026)
- **Dictée** : la reconnaissance d'Android en mode « sur l'appareil uniquement » (Android 12+, pack
  français hors connexion de Google, environ 50 Mo) est utilisée quand le téléphone la propose : plus
  précise, avec ponctuation, le son reste sur le téléphone. Sinon, ou si le français hors connexion
  manque, le petit Vosk livré dans l'APK prend le relais tout seul. La dictée longue est gardée :
  le moteur d'Android est relancé à chaque pause et les phrases sont mises bout à bout jusqu'à
  « Terminer » (5 min). Ligne « Dictée précise » dans l'assistant et dans Réglages → Dictée et modèle
  vocal (vérifie le pack et propose de l'installer, Android 13+).
- **E-mails** : analysés automatiquement toutes les 15 minutes (au lieu de 30), sauf la nuit.
- Page « Où vont mes données ? » et page de confidentialité (locale) mises à jour.

# Version 0.18.0 — événements dictés dans Google Agenda (22/12/2026)
- **Ajouter un événement** (Aujourd'hui, à la place de « Écrire une commande ») : dicter (dictée longue)
  ou écrire ; s'il manque le titre, le jour ou l'heure, CO-PILOTE pose la question (réponse à la voix
  ou par écrit) ; puis la fiche (titre, date, heure, durée, rappel, compte) → Ajouter / Modifier /
  Annuler ; l'événement est écrit dans Google Agenda et la synchronisation est demandée aussitôt.
- **Modifier par la voix** (« déplace la réunion RH à 16 h », « annule… ») : confirmation, puis
  synchronisation immédiate ; de même après une modification faite dans le Calendrier.
- **Fin de la dictée** : bouton « Terminer l'enregistrement » dans la bulle ; le micro devient un carré
  d'arrêt pendant l'écoute.
- **Agendas** : synchronisés toutes les 15 minutes (dès l'installation et après redémarrage), et aussitôt
  après chaque création ou modification. (La carte « Connecter vos agendas » et le bouton « Agendas » du
  Calendrier, ajoutés un moment, ont été retirés : l'agenda était déjà pris en charge.)
- **Mode secrétaire** actif dès l'installation (activé une fois sur les téléphones déjà installés).

# Version 0.19.0 — logo drapeau, thèmes clair et sombre, nouveau widget (22/12/2026)
- **Logo** : le cadran de la montre est le drapeau du Sénégal (vert, jaune, rouge, étoile verte au
  centre, aiguille bleu nuit) ; icônes, monochrome et image Play Store refaites. (Exception voulue à la
  règle « pas de vert », limitée au logo.)
- **Apparence** : Réglages → Affichage → Apparence : sombre (par défaut), claire, ou comme le téléphone.
  Version claire du modèle A : fond beige, cartes blanches, bleu nuit pour l'action, orangé foncé pour
  l'urgence ; contrastes vérifiés par test.
- **Widget** (modèle A, suit l'apparence) : date ; ce qui est en cours ou vient ensuite (carte beige) ;
  chiffres du jour (rendez-vous, tâches, urgentes, temps libre) ; ce qui reste aujourd'hui (grand
  format) ; trois boutons : « Parler » (ouvre CO-PILOTE et lance l'écoute), « + Événement » (ouvre la
  carte Ajouter un événement), « Concentration » (une heure, ou « Reprendre »).
- 0.19.1 : widget bloqué sur « chargement » corrigé (règles R8 pour WorkManager, utilisé par le widget).
- 0.19.2 : widget — la liste « Reste aujourd'hui » a sa propre colonne (Glance limite une colonne à 10 éléments).
- 0.19.3 : « Ajouter un événement » à la voix réparé (constaté sur le TECNO). Quand la carte dictait, la bulle
  du micro s'ouvrait par-dessus et cachait son bouton « Terminer » ; et « Terminer l'enregistrement » comme le
  bouton stop étaient sans effet : la dictée ne s'arrêtait qu'au bout de 5 minutes. Désormais la carte affiche
  seule sa dictée, et tout bouton « Terminer » ou stop l'arrête et envoie le texte à la carte. Une même pause
  n'entraîne plus deux relances du moteur. « 10:00 » (forme écrite par Android) est compris comme 10 h.
- 0.19.4 : **Calendrier** — les points sous les numéros de jour marquent aussi les événements de l'agenda
  (Google Agenda compris, événements de plusieurs jours inclus), plus seulement les tâches et les notes ; point
  rond de 6 dp, bien visible. **Banque des 2 100 questions** — bilan : 56 ont une règle précise, 2 044 passent
  par la recherche dans l'agenda, les tâches et les notes. Cette recherche comprend désormais « hier », « la
  semaine dernière » et « le mois prochain » ; le singulier et le pluriel se rejoignent aussi pour les mots
  courts (« dons »/« don », « canaux »/« canal », « travaux »/« travail ») ; les sigles TD, TP, CV, RH… sont
  gardés ; les verbes passe-partout (« respecter », « prévoir »…) pèsent moitié moins que le sujet. Une question
  sans sujet (« qui dois-je rencontrer cette semaine ? ») liste tout ce qui est prévu sur la période. Un test
  vérifie, pour chacune des 2 044 questions, qu'une note sur son sujet est retrouvée parmi 40 autres.
- 0.20.0 : **Abonnement** (choix du 22/12/2026). Essai gratuit de 30 jours, puis 790 FCFA le mois, 2 370 FCFA les
  3 mois, 7 900 FCFA les 12 mois, payés par Wave ou Orange Money au numéro marchand. Réservés aux abonnés :
  l'assistant vocal et les questions (micro compris), le modèle de langage, la lecture des e-mails, le widget et le
  mode secrétaire (notification fixe, point de contrôle, fin de rendez-vous). Toujours libres : les données,
  l'agenda, les tâches, les notes et les rappels. Trois jours de grâce après la fin ; bandeau « Renouveler » sur
  Aujourd'hui trois jours avant. Réglages → Abonnement : identifiant du téléphone, formule, paiement, « J'ai payé :
  demander mon code sur WhatsApp » (message déjà écrit, envoyé par l'utilisateur), « Coller le code ». Code signé
  ECDSA P-256 (100 caractères), lié à l'identifiant du téléphone, utilisable une fois, vérifié sans réseau ; reculer
  l'horloge ne prolonge rien. Nouveau module privé `:generateur` (« CO-PILOTE Vendeur ») : coller la demande,
  cocher « paiement vu dans Wave / Orange Money », générer, envoyer par WhatsApp, registre exportable. Clé privée
  dans `cle-abonnement.properties` (hors de git, à sauvegarder). Numéros dans `local.properties` :
  `abonnement.paiement` et `abonnement.whatsapp`. Voir `docs/ABONNEMENT.md`.
- 0.20.1 : **Connexion Gmail guidée** (retours d'utilisateurs qui n'arrivaient pas à ajouter leur compte). Le
  projet Google est « En production » mais non validé : Google affiche l'alerte « Google n'a pas validé cette
  application », où beaucoup s'arrêtaient. Avant d'ouvrir Google, une fenêtre explique le chemin (Paramètres
  avancés → Accéder à CO-PILOTE (non sécurisé) → Continuer). Après un échec, un message précis : onglet fermé
  (alerte ou limite de 100 utilisateurs), accès refusé, ou échange final raté. Avant, fermer l'onglet Google ne
  donnait aucun message.
- 0.21.0 : **E-mails par les notifications Gmail** (choix du 22/12/2026, après des utilisateurs bloqués par
  l'alerte « application non validée » de Google). CO-PILOTE lit, sur le téléphone, les notifications de
  l'application Gmail (expéditeur, objet, début du message) une fois l'« Accès aux notifications » accordé :
  plus aucun compte à ajouter, tous les comptes de l'application Gmail sont couverts, aucune limite de Google.
  Seuls les e-mails qui s'affichent en notification sont vus (pas l'historique). Les notifications des autres
  applications sont ignorées. Gardés 14 jours, 100 au plus, dans le téléphone. Analyse, annonces « N nouveaux
  e-mails », point de contrôle et question vocale utilisent cette source. La connexion Google (OAuth) n'est plus
  construite par défaut (`sansGmail=true` dans gradle.properties ; `-PsansGmail=false` la remet) ; son code est
  gardé. APK installé hors Play Store : Android peut demander « Autoriser les paramètres restreints » (expliqué
  dans la carte E-mails).
- 0.22.0 : **Rappels vocaux fiables** (plaintes : « l'application ne parle jamais »). Les rappels sont dits sur le
  volume des ALARMES, plus sur celui des médias (souvent à zéro). La voix part dans un service au premier plan
  (« CO-PILOTE parle… ») : Android ne coupe plus l'application au milieu de la phrase ; s'il refuse le service, la
  voix est dite comme avant. **Mise en route** : « Tout autoriser » demande d'un coup notifications, agenda et
  micro (fenêtres d'Android, dès la première ouverture), puis la dispense d'économie de batterie ; nouvelles lignes
  Voix française (installation si elle manque), Volume des rappels (« Monter le volume »), « Tester la voix » et
  « Rappel d'essai » (un vrai rappel dans 1 minute). L'écran revient à chaque ouverture tant que notifications,
  alarmes exactes, batterie ou volume des alarmes manquent. Nouvelle autorisation déclarée : service au premier
  plan « lecture audio » (FOREGROUND_SERVICE_MEDIA_PLAYBACK).
- 0.22.1 : **Installation débloquée et arrière-plan renforcé.** Google Play Protect bloquait l'installation hors
  Play Store (« Appli bloquée pour protéger votre appareil ») à cause de l'accès aux notifications demandé depuis
  0.21.0 : la lecture des e-mails par notifications est retirée (service non déclaré, code gardé), la connexion
  Google guidée (0.20.1) revient pour Gmail (projet « En production », 100 utilisateurs au plus). Arrière-plan :
  rappels de rendez-vous, tâches et notes programmés en réveil « horloge » (setAlarmClock, jamais retardé par la
  veille) ; **veille permanente** (service au premier plan discret « CO-PILOTE veille sur vos rappels »), relancée à
  l'ouverture, au redémarrage et à chaque alarme ; nouvelle ligne essentielle « Fonctionnement en arrière-plan »
  (Batterie « Sans restriction ») ; consignes HiOS (démarrage auto, cadenas dans les récentes, Phone Master).
- 0.23.0 (24/12/2026) : **Réglages de rappel respectés à la lettre.** Une tâche avec date et heure n'a plus que ses
  propres rappels (avance choisie, puis toutes les 30 min jusqu'à l'heure) : le planificateur, qui la plaçait dans un
  créneau libre des jours d'avant, déclenchait des annonces non demandées. Une tâche datée sans heure n'est annoncée
  que le jour même ; une tâche sans date garde la règle des 30 minutes. L'avance choisie n'est plus relevée à 2 h pour
  une tâche importante : 2 h restent proposées par défaut si rien n'est choisi. Mêmes règles pour les relances.
  Constaté sur le TECNO avec une vraie tâche : « le jour même » suivait 24 h glissantes, une tâche de demain sonnait
  la veille à 20 h ; la règle suit maintenant le jour du calendrier, créneau par créneau.
  Fiche tâche : rappel au choix 2 h, 1 h 30, 1 h, 30 min avant, à l'heure ou « Non » (qui ne sonne plus jamais ;
  avant, « Non » sonnait quand même) ; modifier une tâche ne change plus son rappel. Dicté « dans 20 minutes » : à l'heure.
  **Micro** : moteur de reconnaissance préparé à l'ouverture et gardé d'une dictée à l'autre (avant, il était recréé à
  chaque appui et les premiers mots se perdaient) ; Android 13+ : une seule session segmentée pour toute la dictée au
  lieu d'une relance à chaque pause (vérifié sur le TECNO : micro prêt en 0,17 s, aucun mot perdu) ; bip bref et vibration quand le micro écoute vraiment ; Vosk chargé à l'ouverture.
  **Onglet Notes** (à côté de Tâches) : création, notes à venir et passées, suppression, note → rendez-vous. Le
  Calendrier ne crée plus de notes ; ses points signalent toujours les jours qui en ont.
- 0.23.1 (24/12/2026) : **Suppression dans Google Agenda.** Android ignorait sans rien dire toutes les demandes de
  synchronisation de CO-PILOTE (87 sur le TECNO, aucune suivie) : depuis Android 11, une application doit déclarer
  celles avec lesquelles elle travaille. Déclarations ajoutées (Google Agenda, moteurs de voix et de dictée). Essai
  réel : les demandes passent, mais Android limite Google Agenda à 75 synchronisations par heure, et une demande vise
  tous les comptes. Une seule demande part donc après chaque changement, et la vérification des 15 minutes n'appelle
  Google que s'il reste un changement à envoyer, ou une fois par heure. Hors réseau, le changement part au retour du
  réseau. Textes corrigés : refus de Gmail, voix en préparation, intervalle réel des relances, nom dans l'export.
  Tests automatiques de l'agenda (13, agenda Android simulé avec Mockito) et du manifeste (4) : l'ancien défaut, remis
  volontairement, les fait échouer.
  Ouvrir l'application ne demande plus une synchronisation complète à chaque fois (quota). **Questions** : avec le modèle
  de langage installé, une question ouverte partait vers lui (21 s sur le TECNO, 7 jours seulement, « je ne sais pas ») ;
  la recherche rapide passe maintenant en premier, le modèle ne sert que s'il n'y a rien à chercher. « Je cherche… »
  s'affiche pendant l'attente. Test des 2 100 questions avec le modèle installé (avant : sans).
  Apparence claire : l'heure et les icônes du haut de l'écran redeviennent lisibles (elles étaient blanches sur beige).
  Réglages : le choix touché est surligné tout de suite (avant, l'ancien restait surligné jusqu'à la fermeture de la page).
- 0.24.0 (non publiée) et 0.24.1 (publiée le 25/12/2026) : **Partage de tâches à distance.** Carte « Mes personnes » en haut de Tâches ;
  code envoyé une fois par WhatsApp, sans date d'expiration (demande de l'utilisateur) ; « Confier », « Accepter » ou « Refuser » (aussi depuis la notification) ;
  « Fait », changement d'heure et annulation transmis tout seuls. Serveur Supabase gratuit « co-pilote-partage »
  (`serveur/partage.sql`), enveloppes chiffrées de téléphone à téléphone. Réception par une sonnette (Firebase, signal vide ; demande de l'utilisateur : 1 minute au plus,
  plus de 120 téléphones sans payer), avec une vérification de secours toutes les 30 minutes, à
  l'ouverture et peu après chaque changement, seulement s'il y a au moins une personne. Base 7 → 8 : trois tables
  neuves, rien d'existant n'est touché (test de migration). Textes « Où vont mes données ? » corrigés. Détails, limites
  et choix : `docs/PARTAGE.md`. L'export des données contient les personnes liées, sans leurs clés. Échange complet essayé à
  l'écran sur émulateur avec le vrai serveur (code, notification, accepter, changement d'heure, fait, retrait). Puis, par l'utilisateur, entre
  deux vrais téléphones : tâche confiée, reçue, acceptée, « Fait » revenu. Page de confidentialité mise en ligne avec la version.
  **Tâches sans heure** (défaut trouvé au diagnostic du 25/12) : le rappel suivait la place de la tâche dans le plan du
  jour ; chaque recalcul la repoussait derrière les autres, et une tâche sans date d'importance normale ne sonnait jamais,
  alors que l'écran annonce « toutes les 30 min ». Chaque tâche sans heure a maintenant son propre rythme de 30 minutes
  depuis sa création (règle du 19/12), dans la journée réglée, hors rendez-vous et plages protégées (`SansHeure.kt`).
