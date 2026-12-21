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
