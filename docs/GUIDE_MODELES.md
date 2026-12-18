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

## 3. Le modèle de langage local (phase P4, première moitié faite)

**Ce qui existe (testé par 13 tests, sans modèle réel)** : tout le côté Kotlin. `domain/langage` définit l'interface
`ModeleLangage`, le gabarit de l'invite (format ChatML de Qwen3, réflexion coupée), la grammaire GBNF qui force la réponse
à un JSON fixe, et la relecture stricte de la réponse. Les règles passent toujours en premier ; le modèle n'est consulté que
si elles ne comprennent pas la phrase. Sa réponse est refusée si elle sort du format, si le titre contient un mot absent de
la phrase dite, ou si l'échéance et la durée ne figurent pas dans la phrase. Une commande venue du modèle qui modifie des
données demande toujours une confirmation, même tapée au clavier.

**Ce qui n'existe pas** : le moteur. `MoteurLocal` répond « indisponible » : aucun llama.cpp n'est compilé dans l'application,
aucun modèle n'a été chargé, aucune phrase n'a jamais été comprise par un vrai modèle. Rien n'est donc mesuré (taille
en mémoire, vitesse, qualité du français sur 4 Go).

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

### Ce qui reste à faire (et qui demande votre accord)

1. Télécharger le code de llama.cpp et le NDK Android (plusieurs centaines de Mo), compiler le moteur pour arm64.
2. Écrire le pont JNI et l'import du `.gguf` (SAF, SHA-256 calculé et affiché ; aucune empreinte attendue n'est connue
   à l'avance, donc l'application affichera celle du fichier et vous la comparerez à celle du dépôt).
3. Mesurer sur le TECNO : temps de chargement, mémoire, vitesse, qualité. Décider seulement ensuite si l'IA reste activée par défaut.

- **Sécurité** : le texte d'un e-mail ou d'une page sera toujours traité comme une donnée, jamais comme une instruction.
  L'invite ne contient que la phrase dite (nettoyée : balises de conversation et caractères de contrôle retirés), jamais
  vos tâches ni votre agenda.

## Supprimer un modèle

Réglages Android, applications, Bras droit, stockage, effacer les données : cela supprime aussi vos tâches, réglages et
connexion Gmail. Il n'y a pas encore de bouton dédié pour retirer seulement un modèle.
