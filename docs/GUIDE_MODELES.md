# Guide des modèles

Trois choses « de modèle » dans Bras droit : la voix qui parle, la voix qui écoute, et (plus tard) un modèle de langage.
Aucun modèle n'est dans le dépôt ni dans l'APK : vous les importez vous-même, ils restent sur le téléphone.

## 1. La voix qui parle (synthèse vocale)

- C'est la synthèse vocale **d'Android**, pas un modèle de Bras droit. L'application demande le français (France).
- Il faut une voix française installée **qui fonctionne hors ligne** (vous m'avez dit qu'il y en a une sur votre téléphone).
  Pour vérifier : réglages Android, langue, synthèse vocale, moteur et voix, français, télécharger les données si besoin.
  Je ne connais pas l'emplacement exact de ce réglage sur HiOS : il peut différer.
- Si la voix n'est pas prête, l'application garde la phrase en attente et la dit dès que la voix est prête. Si aucune voix
  française n'existe, un message s'affiche sur la carte voix et l'application ne parle pas.
- **Non vérifié** : la qualité et le volume de votre voix sur votre TECNO. L'émulateur n'a pas de son : je n'ai jamais entendu une phrase.

## 2. La voix qui écoute (Vosk)

| | |
|---|---|
| Modèle | `vosk-model-small-fr-0.22` (français, petit), archive `.zip` |
| Taille | environ 41 Mo |
| Licence | Apache 2.0 d'après la page officielle des modèles (vérifiée le 2026-12-18) |
| Source | https://alphacephei.com/vosk/models |
| Empreinte SHA-256 attendue | `cabf6180e177eb9b3a9a9d43a437bd5e549f3a7d09525e5d69a3fed787be12ad` |
| Où il va | stockage privé de l'application (`filesDir/vosk/model`), supprimé avec les données de l'application |

**D'où vient l'empreinte.** Le site ne publie pas d'empreinte. J'ai téléchargé l'archive moi-même le 2026-12-18 et calculé
son SHA-256 : c'est celle ci-dessus. Elle prouve que le fichier que vous importez est identique à celui que j'ai testé,
pas qu'il est « authentique » au sens d'une signature de l'éditeur.

### Importer le modèle

1. Télécharger `vosk-model-small-fr-0.22.zip` depuis la page ci-dessus.
2. Vérifier l'empreinte (facultatif, l'application le fait aussi) :
   ```powershell
   Get-FileHash .\vosk-model-small-fr-0.22.zip -Algorithm SHA256
   ```
3. Copier le fichier sur le téléphone (dossier Téléchargements), par câble ou autrement.
4. Dans l'application, écran Aujourd'hui, carte voix : **Importer le modèle vocal**, choisir le `.zip`.
5. L'application vérifie l'empreinte, décompresse (avec protection contre les chemins piégés dans l'archive), puis
   affiche que le modèle est prêt. En cas d'empreinte différente, elle refuse et supprime ce qu'elle avait écrit.

### Ce qu'il faut savoir sur la précision

- Taux d'erreur annoncés par l'éditeur pour ce modèle : environ **24 %** (Common Voice), **19 %** (MTEDx), **27 %**
  (podcasts). Cela veut dire qu'un mot sur quatre ou cinq peut être faux.
- C'est pourquoi les commandes vocales sont des **règles simples** (pas de langage libre) et pourquoi toute commande qui
  modifie des données (fait, reporter, ajouter) répète ce qu'elle a compris et attend « oui » ou « non ».
- **Non vérifié** : la reconnaissance réelle. L'émulateur n'a pas de micro : j'ai vérifié que le modèle se charge
  (environ 3 secondes) et que l'écoute démarre, jamais qu'une phrase est comprise. Votre accent, le bruit, le temps de
  chargement sur 4 Go de mémoire sont à tester sur le téléphone.
- Un modèle plus grand serait plus précis mais plus lourd. Je ne l'ai pas essayé.

## 3. Le modèle de langage local (phase P4, essayé sur émulateur avec un petit modèle)

**Ce qui existe (testé par 13 tests, sans modèle réel)** : tout le côté Kotlin. `domain/langage` définit l'interface
`ModeleLangage`, le gabarit de l'invite (format ChatML de Qwen3, réflexion coupée), la grammaire GBNF qui force la réponse
à un JSON fixe, et la relecture stricte de la réponse. Les règles passent toujours en premier ; le modèle n'est consulté que
si elles ne comprennent pas la phrase. Sa réponse est refusée si elle sort du format, si le titre contient un mot absent de
la phrase dite, ou si l'échéance et la durée ne figurent pas dans la phrase. Une commande venue du modèle qui modifie des
données demande toujours une confirmation, même tapée au clavier.

**Le moteur est compilé et a été essayé une fois sur l'émulateur** (llama.cpp b13455, commit `752103e9`, récupéré par
`scripts/recuperer-llama.ps1`, non versionné) avec un pont JNI de 150 lignes (`app/src/main/cpp/moteur.cpp`) : un contexte neuf par
demande, réponse gloutonne, grammaire GBNF appliquée par llama.cpp, délai de 20 s **appliqué dans le calcul natif** (il interrompt aussi la
lecture de l'invite). L'APK embarque arm64-v8a (téléphone) et x86_64 (émulateur).

### Essai du 2026-12-18 : Qwen3-1.7B Q4_K_M (1,28 Go) sur l'émulateur

Importé (SHA-256 `d2387ca2dbfee2ffabce7120d3770dadca0b293052bc2f0e138fdc940d9bc7b5`, identique à celui du dépôt). Sur l'émulateur (3 Go de RAM, CPU émulé) la phrase « penser appeler directeur demain » n'a **pas reçu de réponse en 240 s** (l'application a même signalé un blocage pendant l'import du fichier de 1,28 Go, à surveiller). Ce chiffre ne dit rien du TECNO ; il reste à mesurer sur le téléphone. Coupure de sécurité : 45 s.

### Essai du 2026-12-18 : Qwen3-0.6B Q4_0 (429 Mo) sur l'émulateur

Fichier : dépôt `ggml-org/Qwen3-0.6B-GGUF`, `Qwen3-0.6B-Q4_0.gguf` (ce dépôt n'a pas de Q4_K_M). SHA-256 mesuré
`da2572f1…417d4`, **identique** à celui que la page Hugging Face publie pour ce fichier ; fiche du dépôt : Apache 2.0. Import par
l'écran Réglages : fonctionne, empreinte affichée.

| Constat | Détail |
|---|---|
| Le modèle se charge | oui, via le pont JNI |
| La grammaire GBNF est acceptée par llama.cpp | oui : toutes les sorties étaient du JSON au bon format |
| Vitesse | **30 à 75 s par phrase sur l'émulateur** (processeur émulé, 3 Go de mémoire, système saturé). Ce chiffre **ne dit rien** sur le TECNO : non mesuré |
| Délai de 20 s | vérifié : calcul interrompu à 20,1 s, l'application répond alors « Je n'ai pas compris… » (comportement par règles) |
| Qualité du 0,6B | **médiocre**. Sans exemples dans l'invite, il répondait « ma journée » à tout. Avec 5 exemples : « penser appeler directeur demain » donne bien *ajouter / demain*, mais le titre était tronqué (« directe », refusé par la relecture stricte car absent de la phrase) ; « relire rapport demain » donne *fait* au lieu de *ajouter*. 3 phrases essayées en tout : ce n'est pas une évaluation |

Conséquences : (1) les garde-fous ont servi : un titre tronqué est refusé, et une mauvaise action sur des données demande de toute façon
votre confirmation ; (2) le 0,6B ne suffit pas pour un usage fiable ; le 1,7B (environ 1,28 Go) reste à essayer, avec les mêmes limites de
mesure tant que le TECNO n'est pas testé ; (3) l'émulateur a plusieurs fois planté (« le système ne répond pas ») pendant les calculs :
j'ai baissé la priorité et le nombre de threads du calcul (2 au plus), sans pouvoir dire ce que cela donne sur un vrai téléphone.

**Importer un modèle** : Réglages, carte « Compréhension du langage libre (expérimental) », « Importer un modèle (.gguf) ».
L'application vérifie seulement que le fichier commence par `GGUF`, le copie dans son stockage privé et affiche son SHA-256 :
comparez-le à celui de la page officielle du modèle (je n'ai lu aucune empreinte officielle, donc rien n'est « attendu »).
Un fichier GGUF est lu par du code C++ : n'importez que des fichiers de sources que vous jugez sûres.

**Réserve connue (arm64)** : le moteur est compilé pour les processeurs avec instructions `dotprod` (Cortex-A76 et plus). Je pense que
votre TECNO en a (Helio G100 ou Dimensity 7020 selon la version), sans l'avoir vérifié ; sur un processeur plus ancien, l'application
planterait au premier usage du modèle.

### Licences vérifiées en ligne le 2026-12-18 (recherche web, sources secondaires)

| Élément | Résultat | Réserve |
|---|---|---|
| llama.cpp | MIT (README et Wikipédia) | je n'ai pas lu le fichier LICENSE du dépôt |
| Qwen3-1.7B (GGUF, dépôt ggml-org) | Apache 2.0 | page officielle `Qwen/Qwen3-1.7B-GGUF` non lue directement |
| Qwen3-0.6B (GGUF) | Apache 2.0 | idem |

### Tailles relevées sur des dépôts tiers (non mesurées par moi)

- Qwen3-1.7B Q4_K_M : environ **1,28 Go** (deux dépôts concordent). C'est le modèle par défaut envisagé pour 4 Go de mémoire.
- Qwen3-0.6B Q4_K_M : environ **0,46 à 0,48 Go**, repli si le 1,7B est trop lent ou trop lourd.
- Ces fichiers ne se téléchargent pas dans l'application : vous les importez, comme Vosk.

### Ce qui reste à faire

1. Essayer Qwen3-1.7B (1,28 Go, à télécharger avec votre accord) et comparer avec le 0,6B.
2. Mesurer sur le TECNO : temps de chargement, mémoire, vitesse, qualité sur vos vraies phrases.
3. Décider ensuite seulement si l'on recommande ce réglage ; sinon il reste facultatif et désactivé tant qu'aucun fichier n'est importé.

- **Sécurité** : le texte d'un e-mail ou d'une page sera toujours traité comme une donnée, jamais comme une instruction.
  L'invite ne contient que la phrase dite (nettoyée : balises de conversation et caractères de contrôle retirés), jamais
  vos tâches ni votre agenda.

## Supprimer un modèle

Réglages Android, applications, Bras droit, stockage, effacer les données : cela supprime aussi vos tâches, réglages et
connexion Gmail. Il n'y a pas encore de bouton dédié pour retirer seulement un modèle.
