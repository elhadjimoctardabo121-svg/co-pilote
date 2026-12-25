# Fiabilité : ce qui est vérifié, ce qui ne l'est pas

Règle du projet : ne jamais dire qu'une chose marche sans l'avoir exécutée, ne jamais simuler une fonction, dire « je ne
sais pas » plutôt qu'inventer. Ce document applique cette règle à l'application elle-même.
État au 25 décembre 2026, version 0.24.1.

## 1. Contrôles automatiques

| Contrôle | Résultat |
|---|---|
| ktlint (style), detekt (analyse statique) | passent |
| Tests | **392 : 390 réussis, 0 échec**, 2 sautés (voir plus bas) |
| dont `:core:domain` | 359 : rappels, tâches sans heure, relances, planning, voix, questions, partage chiffré, abonnement |
| dont `:app` | 17 : manifeste, Gmail, serveur de partage, tâches |
| dont `:core:data` | 15 : agenda, migration de la base |
| dont `:core:ui` | 1 : contraste des couleurs |

Les 2 tests sautés passent par le vrai serveur de partage. On les lance à la demande (`PARTAGE_REEL=oui`).
Les tests couvrent la **logique**. Aucun test automatique ne regarde les écrans.

## 2. Vérifié sur un vrai téléphone (TECNO CAMON 40 Pro, Android 16)

| Fonction | Ce qui a été constaté | Version |
|---|---|---|
| Rappel, application fermée | sonné et dit à voix haute | 0.23.1 |
| Redémarrage du téléphone | 25 rappels reprogrammés seuls, sans ouvrir l'application | 0.23.1 |
| Mise à jour | 15 rappels retrouvés aux mêmes heures, autorisations gardées | 0.24.1 |
| Dictée | micro prêt en 0,17 s, aucun mot perdu | 0.23.x |
| Questions, thème clair, onglet Notes | essayés à l'écran | 0.23.1 |
| Google Agenda | suppression d'un événement bien reçue | 0.23.1 |
| Partage entre deux téléphones | tâche confiée, reçue, acceptée, puis « Fait » revenu ; constaté par l'utilisateur | 0.24.1 |

## 3. Vérifié sur l'émulateur seulement (Android 14, version 0.24.1)

- Les cinq onglets, en clair et en sombre, sans plantage ; ajout et suppression d'un rendez-vous et d'une note ;
  création, modification et fin d'une tâche ; export des données.
- Rappel sonné et dit à l'heure exacte, application fermée ; rappels retrouvés après un redémarrage.
- Partage avec le vrai serveur : tâche reçue en 1,8 s application arrêtée, 3,7 s en veille profonde forcée ; code,
  notification, accepter, changement d'heure, « Fait », retrait d'une personne. « Refuser » : tests automatiques seulement.

## 4. Pas encore vérifié

- **Le rappel toutes les 30 minutes des tâches sans heure** (règle réécrite dans la 0.24.1) : tests automatiques
  réussis, pas encore entendu sur un téléphone.
- **Le délai du partage sur de vrais téléphones** n'a pas été mesuré, ni la batterie consommée sur plusieurs jours.
- **Un téléphone sans services Google** : la vérification chaque minute est vue sur l'émulateur seulement.
- **La connexion Gmail guidée avec un nouveau compte**, et le délai exact de Google pour appliquer une suppression.
- **Android 8 à 12** : corrections faites d'après l'analyse du code, jamais essayées.
- **Le widget** n'a pas été réessayé dans la 0.24.1.
- L'heure du haut de l'écran est apparue **une fois** noire sur fond sombre, sur l'émulateur ; jamais reproduit.

## 5. Limites connues

- **Certains téléphones coupent les applications en arrière-plan** (Tecno, Infinix, Xiaomi…). Il faut accorder la
  batterie « Sans restriction » et le démarrage automatique ; CO-PILOTE montre le chemin.
- **Tâches sans heure** : plusieurs tâches sans heure font parler le téléphone souvent (chacune toutes les 30 minutes,
  dans la journée réglée). « Fait », ou une heure fixée, les calme.
- **Une tâche sans échéance n'est jamais « en retard »**.
- **Google Agenda** : Android limite le nombre de synchronisations par heure ; un changement peut attendre.
- **Gmail** : application non validée par Google, donc un avertissement à la connexion et 100 utilisateurs au plus. Seuls
  les 20 derniers e-mails de 7 jours sont analysés, d'après des mots français.
- **Partage** : offre gratuite du serveur ; voir les limites dans `PARTAGE.md`. Les liens ne suivent pas un changement de
  téléphone.
- **Le fuseau est fixe** (Africa/Dakar) ; un voyage ne le change pas.
- **Les alarmes exactes** reposent sur `USE_EXACT_ALARM`, que le Play Store réserve aux réveils et aux agendas.

## 6. Ce que fait le planificateur

- Même entrée, même sortie : ni hasard, ni IA. Il place les tâches dans les créneaux libres (hors plages protégées et
  rendez-vous), garde un tampon de 15 %, met les tâches exigeantes le matin et signale la surcharge.
- Il ne devine pas vos plages protégées, n'abandonne rien à votre place et ne déplace rien sans le dire.
- Le plan ne décide pas des rappels : ils suivent vos réglages, ou la règle des 30 minutes pour une tâche sans heure.

## 7. Autorisations et réseau

| Autorisation | Pourquoi |
|---|---|
| Agenda (lire, écrire) | afficher vos rendez-vous ; ajouter, modifier ou supprimer quand vous le demandez |
| Micro | écouter une commande ou une dictée, quand vous touchez le bouton ; le son n'est ni gardé ni envoyé |
| Notifications, vibration | rappels, brief, bilan, tâches confiées |
| Alarmes exactes, démarrage | sonner à l'heure et reprogrammer après un redémarrage |
| Batterie, service au premier plan | veiller sur les rappels et finir une phrase, application fermée |
| Réception Firebase (`c2dm.RECEIVE`) | recevoir le signal « il y a du courrier » du partage |
| Internet | seulement les services ci-dessous |

| Serveur | Quand |
|---|---|
| Google (Gmail) | si vous connectez un compte : analyse à la demande, nombre de non-lus toutes les 15 minutes (réglable) |
| Supabase, Paris | si une personne est liée : enveloppes chiffrées des tâches confiées |
| Firebase, de Google | si une personne est liée : signal vide |
| huggingface.co, alphacephei.com | si vous téléchargez un modèle, une seule fois |

- Trafic en clair interdit ; aucune statistique, aucune publicité, aucun compte CO-PILOTE, pas de sauvegarde en ligne.
- Les jetons Gmail et les clés du partage sont chiffrés par le Keystore d'Android.
- Un e-mail ou une tâche reçue est une donnée non fiable : elle ne peut que **proposer**, jamais agir sans votre accord.

## 8. Ce que l'application ne fait pas, volontairement

Aucune fonction médicale ni bancaire. Aucune écriture ni suppression dans Gmail. Aucune lecture des autres messages
(SMS, WhatsApp). Aucune écoute permanente.
