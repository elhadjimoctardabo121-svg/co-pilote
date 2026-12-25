# Partage de tâches entre deux téléphones

## Pour l'utilisateur

Les deux personnes doivent avoir CO-PILOTE **0.24.1 ou plus récent**, et internet.

1. Moussa : onglet Tâches, « Ajouter une personne ». WhatsApp s'ouvre avec un message et un code ; il l'envoie à Awa.
2. Awa : copie le message, puis onglet Tâches, « Ajouter une personne », « J'ai reçu un code », « Coller le code ».
3. Quelques instants plus tard (deux minutes au plus en temps normal), chacun voit l'autre dans « Mes personnes ». Le code ne sert plus à rien.
4. Moussa touche « Confier » sous une tâche et choisit Awa. Awa accepte ou refuse.
5. Quand Awa touche « Fait », la tâche se termine chez Moussa. Si Moussa change l'heure, Awa est prévenue.

- Recevoir une tâche est gratuit ; confier est réservé aux abonnés.
- La tâche confiée reste dans la liste de celui qui la confie, avec les rappels qu'il a réglés.
- Chez Awa, le titre et l'heure suivent Moussa ; la durée, la priorité et l'avance des rappels restent les siennes.
- Le code n'expire jamais et sert une seule fois. Une fois liées, deux personnes le restent jusqu'à « Retirer cette personne ».
- Un « Fait » annulé dans les 10 secondes ne part pas.
- « Reprendre » annule la tâche chez l'autre. « Retirer cette personne » arrête tout échange ; les tâches acceptées restent.
- Les liens sont sur le téléphone : changer de téléphone demande un nouveau code.

## Le serveur

Projet Supabase gratuit « co-pilote-partage » (Paris). Tout est dans `serveur/partage.sql` : une table fermée et trois
fonctions, déposer, relever, effacer. Le serveur voit une boîte (une empreinte), une enveloppe chiffrée, l'heure et
l'adresse internet de l'appareil. Une enveloppe est effacée dès sa réception, sinon après 30 jours.

Dans `local.properties` (hors de git) :

```
partage.url=https://….supabase.co
partage.cle=sb_publishable_…
```

La clé publique est faite pour être dans une application. La clé secrète (`sb_secret_…`) ne doit jamais y être : la
construction s'arrête si on l'y met. Sans ces deux lignes, la fonction n'apparaît pas.

Limite connue : la clé publique se trouve dans l'application, donc quelqu'un de malveillant pourrait remplir le serveur
(50 000 enveloppes au plus) et bloquer les envois. Il ne pourrait rien lire. Les tâches attendraient sur les téléphones.

Limites de l'offre gratuite : 500 Mo de base, 5 Go de trafic par mois, mise en pause après une semaine sans aucune
activité. Pour changer de serveur, écrire une autre version de `Facteur` (domaine) ; rien d'autre ne change.

## La sonnette

Pour ne pas demander chaque minute, le téléphone est prévenu par Firebase Cloud Messaging (gratuit) :

1. Une enveloppe est déposée ; la base appelle la fonction `sonner` (`serveur/sonner/index.ts`).
2. La fonction envoie un signal vide au téléphone qui attend. Google ne reçoit ni la tâche, ni les noms.
3. Le téléphone relève son courrier. Par sécurité, il vérifie aussi de lui-même toutes les 30 minutes ; chaque minute
   s'il n'a pas les services Google, si le serveur n'a pas répondu ou si du courrier attend de partir.

Mesuré le 25/12/2026 (émulateur Android 14, vrai serveur, application arrêtée) : 1,8 s écran allumé, 3,7 s en veille
profonde (Doze forcé). Sans sonnette, passages constatés toutes les 62 secondes. Le même jour, une tâche a
été confiée, reçue, acceptée et terminée entre deux vrais téléphones ; le délai n'y a pas été chronométré.

Mise en place : `serveur/sonnette.sql` ; la fonction `sonner`, sans vérification de JWT (elle ne fait rien d'autre que
sonner une fois une enveloppe déjà déposée) ; le secret `FIREBASE_COMPTE` (compte de service Firebase), seulement dans
Supabase ; `google-services.json` à la racine du projet, hors de git (identifiants publics de l'application).

## Le chiffrement

- Code : 128 bits au hasard et un contrôle de recopie. Il chiffre seulement les deux présentations, puis il est oublié.
- Clé du lien : ECDH P-256, puis HKDF-SHA-256 avec le code comme sel. Lire plus tard la conversation WhatsApp ne
  suffit donc pas pour lire les tâches.
- Enveloppes : AES-256-GCM, liées à leur boîte, numérotées (pas de rejeu), taille arrondie à 256 octets.
- Les clés sont gardées dans la base du téléphone, chiffrées par le Keystore Android.
- Limite connue : quelqu'un qui intercepte le code AVANT Awa peut se lier à sa place. Le code ne doit être envoyé qu'à
  la bonne personne ; Moussa voit alors une personne liée alors qu'Awa dit que son code ne marche pas : il la retire.

## Essais

- `core:domain` : deux téléphones complets et un faux serveur (pannes, doublons, rejeu, code réutilisé, retrait).
- Avec le vrai serveur, à la demande : variable `PARTAGE_REEL=oui`, puis `:app:testDebugUnitTest`.
