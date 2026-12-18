# Brancher Gmail (lecture seule)

Sans cette configuration, la carte « E-mails » de l'écran Aujourd'hui affiche « Non configuré » : rien n'est lu, rien n'est envoyé.

## Ce que fait l'application

- Connexion OAuth 2.0 avec PKCE dans le **navigateur** du téléphone : l'application ne voit jamais votre mot de passe. Pas de secret client.
- Autorisation demandée : `gmail.readonly` uniquement (lecture, aucune écriture, aucun envoi, aucune suppression).
- Option « Annoncer les nouveaux e-mails » (désactivée par défaut) : toutes les 30 min, seuls les identifiants des non-lus sont demandés, pour dire « vous avez N nouveaux e-mails ». Rien d'autre n'est lu.
- À votre demande (bouton « Analyser mes e-mails », jamais en arrière-plan), l'application lit pour vos 20 derniers e-mails de la boîte de réception (7 jours) : l'expéditeur, l'objet et le résumé fourni par Gmail. Ni le corps complet, ni les pièces jointes.
- L'analyse est faite sur le téléphone, par règles (« merci de », « avant le 24 décembre », « urgent »…), sans IA ni serveur.
- Le texte d'un e-mail est de la donnée non fiable : il ne peut produire qu'une **proposition** de tâche. Rien n'est créé sans un clic sur « Ajouter à mes tâches ». Aucun lien n'est suivi, aucune commande n'est exécutée.
- Aucun e-mail n'est enregistré. Seuls les identifiants des messages déjà traités sont retenus, pour ne pas les reproposer.
- Les jetons sont chiffrés avec une clé du Keystore Android. « Déconnecter » les révoque chez Google puis les efface.
- Serveurs contactés : `accounts.google.com` (dans le navigateur), `oauth2.googleapis.com`, `gmail.googleapis.com`. HTTPS seulement. Android ne permet pas d'interdire d'autres domaines dans `network_security_config` : la liste est aussi imposée dans le code.

## Ce que vous devez faire (une fois, dans la console Google Cloud)

1. Créer un projet sur <https://console.cloud.google.com> et activer l'API Gmail.
2. Écran de consentement OAuth : type « Externe », ajouter votre propre adresse Gmail comme **utilisateur test**, ajouter la portée `.../auth/gmail.readonly`.
3. Identifiants > Créer des identifiants > ID client OAuth > type **Android** : nom de package `app.brasdroit` et l'empreinte **SHA-1** de la clé de signature. En debug : `keytool -list -v -keystore %USERPROFILE%\.android\debug.keystore -alias androiddebugkey -storepass android -keypass android`. Une clé de signature différente (version finale) demande un autre identifiant.
4. Dans `local.properties` (ignoré par git, ne le commitez jamais) :

```
gmail.clientId=XXXXXXXXXXXX-xxxxxxxx.apps.googleusercontent.com
```

   Par défaut, le schéma de retour est `com.googleusercontent.apps.<début de l'identifiant>`. S'il faut un autre schéma, ajoutez `gmail.redirectScheme=...`.
5. Recompiler et réinstaller.

## Limites à connaître

- Tant que l'application reste en mode « Test » chez Google (utilisateur test, application non vérifiée), **le jeton expire au bout de 7 jours** : il faudra vous reconnecter chaque semaine. Une application publiée avec une portée restreinte comme `gmail.readonly` demande une vérification Google (et, pour un usage public, un audit de sécurité). Ce sont des règles de Google, relevées sur des sources secondaires : à confirmer dans la documentation officielle.
- Google affichera « application non vérifiée » : c'est normal pour un usage personnel.
- Le schéma de retour de l'identifiant Android n'a pas pu être vérifié de bout en bout : si Google refuse le retour, c'est la première chose à regarder.
