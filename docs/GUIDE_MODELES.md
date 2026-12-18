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

## 3. Le modèle de langage local (phase P4, pas commencé)

Rien de ce qui suit n'existe encore dans l'application. C'est le plan, à confirmer avant de coder.

- **Rôle** : comprendre une phrase libre et la traduire en commande stricte (JSON contraint par une grammaire GBNF), que le
  code Kotlin valide. Le modèle ne calcule jamais une date, un score ni un horaire. Sans modèle, l'application marche comme aujourd'hui.
- **Moteur prévu** : llama.cpp, appelé par JNI, avec un modèle au format GGUF quantifié Q4_K_M.
- **Modèle par défaut envisagé** pour 4 Go de mémoire : Qwen3-1.7B. Un modèle plus petit serait le repli.
- **À faire avant d'écrire une ligne** : vérifier en ligne la licence exacte du dépôt llama.cpp (annoncée MIT) et celle du
  modèle choisi sur sa page officielle ; relever la taille réelle du fichier ; mesurer la mémoire et la vitesse sur le
  téléphone. **Aucun chiffre de taille, de mémoire ou de vitesse n'est donné ici : je ne les ai pas mesurés.**
- **Import prévu** comme pour Vosk : vous placez le `.gguf` vous-même, l'application vérifie son SHA-256, le copie dans
  son stockage privé. Les fichiers `.gguf` ne sont jamais commités (`.gitignore`) ni livrés dans l'APK.
- **Sécurité** : le texte d'un e-mail ou d'une page sera toujours traité comme une donnée, jamais comme une instruction ;
  toute action passera par une confirmation.

## Supprimer un modèle

Réglages Android, applications, Bras droit, stockage, effacer les données : cela supprime aussi vos tâches, réglages et
connexion Gmail. Il n'y a pas encore de bouton dédié pour retirer seulement un modèle.
