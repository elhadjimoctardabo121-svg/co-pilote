# Abonnement CO-PILOTE : mode d'emploi du vendeur

## Une seule fois

1. **Clé des codes** : `bash scripts/creer-cle-abonnement.sh` crée `cle-abonnement.properties` (clé privée, hors de
   git). **Sauvegardez ce fichier ailleurs** (clé USB, coffre). Perdu : plus aucun code ne pourra être fait pour les
   CO-PILOTE déjà installés. Volé : quelqu'un pourrait fabriquer des codes.
2. **Numéros** dans `local.properties` (hors de git) :
   ```
   abonnement.paiement=77 123 45 67
   abonnement.whatsapp=221771234567
   ```
   `paiement` est affiché au client tel quel ; `whatsapp` est au format international, sans « + ».
3. Construire : `./gradlew assembleRelease`. CO-PILOTE est dans `app/build/outputs/apk/release/`, le générateur
   dans `generateur/build/outputs/apk/release/`. **Ne publiez jamais l'APK du générateur** : il contient la clé
   privée.

## Pour chaque client

1. Le client choisit sa formule dans CO-PILOTE (Réglages → Abonnement), paie au numéro marchand, puis touche
   « J'ai payé : demander mon code sur WhatsApp ». Vous recevez un message avec la formule, son identifiant
   (ex. `K7F2-9QXM`) et, souvent, la référence du paiement.
2. **Vérifiez le paiement dans votre application Wave ou Orange Money**, jamais sur une capture d'écran.
3. Dans WhatsApp, appui long sur le message → Copier (ou Partager → CO-PILOTE Vendeur). Dans le générateur :
   « Coller la demande du client » remplit l'identifiant, la formule et la référence.
4. Ajoutez le numéro WhatsApp du client (facultatif), cochez « J'ai vu ce paiement », touchez « Générer le code »,
   puis « Envoyer par WhatsApp » et envoyez.
5. Le client copie votre message et touche « Coller le code » dans CO-PILOTE.

## Règles

- Réservés aux abonnés après les 30 jours d'essai : assistant vocal et questions, modèle de langage, e-mails, widget,
  mode secrétaire, **confier une tâche** (en recevoir est gratuit). Le reste est toujours libre.
- Un code vaut pour **un seul téléphone** (son identifiant) et **une seule fois**. Les durées s'ajoutent bout à bout :
  un code acheté pendant l'essai ou avant la fin commence après la période en cours.
- Une réinstallation ou « Effacer les données » donne un nouvel identifiant : faites un nouveau code pour la durée
  restante (sans faire payer).
- Le registre (date, identifiant, formule, prix, client, référence) reste dans le générateur ; « Exporter » l'envoie
  en CSV (tableur).
- Limite connue : le code source est public. Quelqu'un de très habile peut recompiler CO-PILOTE sans abonnement.
