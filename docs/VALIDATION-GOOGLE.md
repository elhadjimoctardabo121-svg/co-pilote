# Validation Google de CO-PILOTE — dossier à compléter

## Où en est-on (au 21 décembre 2026)
- Projet Google Cloud : `co-pilote-518113`. Écran de consentement : « En production », **non validé**
  (constaté lors de la configuration de Gmail ; à revérifier par vous dans la console, je n'y ai pas accès).
- Conséquence : **100 nouveaux utilisateurs au plus** (« OAuth user cap ») et l'écran « Google n'a pas
  validé cette application » à la connexion. Le compteur est dans la console : Google Auth Platform →
  Audience → « OAuth user cap ». Merci de me dire le chiffre affiché.
- Au-delà de 100, CO-PILOTE affiche un message clair (voir `CourrielsViewModel`) ; agenda, tâches et
  rappels fonctionnent sans Gmail.

## Autorisations demandées (identiques au code)
| Autorisation | Pourquoi | Où dans le code |
|---|---|---|
| `https://www.googleapis.com/auth/gmail.readonly` | Lire à voix haute les e-mails importants ; lecture seule | `gmail/GmailAcces.kt` |

**Aucune autre autorisation Google n'est demandée.** Les agendas Google (plusieurs comptes) passent par
les comptes ajoutés au téléphone (Android synchronise lui-même) : pas d'autorisation Google Agenda à
valider. Aucune nouvelle autorisation n'a été ajoutée dans cette mise à jour.

## Pièces à fournir à Google
1. **Page d'accueil** et **politique de confidentialité** publiques, sur un domaine vous appartenant :
   `docs/site/index.html`, `docs/site/confidentialite.html` (à publier ; je ne publie rien sans votre accord).
2. **Propriété du domaine** prouvée dans Google Search Console (même compte Google que la console Cloud).
3. **Vidéo de démonstration** (YouTube non répertoriée), en anglais ou sous-titrée :
   - montrer l'écran de consentement avec l'ID client OAuth et l'autorisation `gmail.readonly` ;
   - montrer l'usage : Réglages → Gmail → connexion, puis « mes e-mails importants » lus à voix haute ;
   - montrer que rien n'est envoyé ni modifié (lecture seule), et la déconnexion.
4. **Justification de l'autorisation restreinte** (`gmail.readonly` est « restreinte ») : Google exige
   en plus une **évaluation de sécurité (CASA)** par un organisme agréé, payante, renouvelée chaque année.
   À décider : la faire, ou garder Gmail limité à 100 utilisateurs (test), ou retirer Gmail.

## Points à confirmer par vous
- Le nombre d'utilisateurs déjà comptés (« OAuth user cap »).
- Publication des pages du site (GitHub Pages) : à votre accord.
- Évaluation CASA : oui / non.
