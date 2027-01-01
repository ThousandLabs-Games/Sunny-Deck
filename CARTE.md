# Carte du code : Sunny Deck 3 (télécommande universelle et grand écran)
Page locale dans une WebView (`app/src/main/assets`), pont Java, moteur infrarouge en C++.

| Sujet | Fichier | Repère |
|---|---|---|
| Écrans | assets/appli.js | `V.accueil`, `V.essai`, `V.tele`, `V.clim`, `V.sequences`, `V.programmes`, `V.guide` |
| Onglets et tiroirs (carré en haut) | assets/appli.js | `ONG` (1re fonction = ouverture), `ongDe`, `tiroir`, `titre` |
| Classe : partage QR, sondage, quiz, questions, tirage, appel (`V.appel`, sans serveur) | assets/appli.js `V.partage`, `V.sondage`, `V.tirage`, `clRecu` ; Classe.java (serveur port 8090, à part de l'écran) ; assets/classe.html, qr.js | élèves : clé `k` du QR ; ordinateur : cookie `sd` après accord |
| Panneau Classe sur le grand écran | Ecran.java `cl` ; assets/appli.js `clMontrer`, `clCacher` ; assets/ecran.html `classe`, `qrDessin` | QR envoyé en modules `{n,b}` |
| Transfert Wi-Fi | Classe.java `recevoir`, `donner` ; assets/appli.js `V.transfert` | gros envois : `Http.Flux`, corps lu par `Http.Borne` |
| Données par appli | Donnees.java ; assets/appli.js `V.donnees`, `donRecu` | accès accordé dans les réglages |
| Guide et nouveautés | assets/appli.js | `const G=` |
| Types d'appareils, libellés et icônes des touches | assets/touches.js | `CAT`, `T`, `MODE`, `OPT` |
| Couleurs, tailles | assets/style.css | `:root`, `.nuit` |
| Pont page / téléphone, volume, fichiers | java/.../MainActivity.java | `class Pont` |
| Exécuter une commande ou une séquence | Moteur.java | |
| Programmes horaires | Programmes.java | |
| Bibliothèque et mises à jour des applis | MisesAJour.java, assets/appli.js | `LISTE` (applis connues d'avance), `catalogue`, `V.applis` ; une nouvelle appli publiée s'ajoute seule par le catalogue |
| Porte d'Atlas (commandes venues de l'assistant) | Porte.java (`call`, une méthode par action) ; assets/appli.js `atlasPage` ; côté Atlas : Porte.kt et cerveau/Sunny.kt | vérifie l'empreinte du certificat ; toute valeur est bornée ; réponse JSON dans `r` |
| Dessins d'Atlas au tableau | Porte.java `dessin` (vérifie chaque trait) ; Ecran.java `dessiner`, `cleDessin`, route `/dessin` ; assets/ecran.html `dessin`, `dTrait`, `dPas` | feuille de 1,6 sur 1, points entre 0 et 1 ; `dn` dans l'état dit qu'un dessin a changé |
| Catalogue et correctifs (petites mises à jour) | outils/correctifs/correctifs.py, .github/workflows/catalogue.yml ; côté téléphone Correctif.java | version GitHub `correctifs` (préversion, jamais « latest ») |
| Grand écran : session, fichiers, ordres, écrans autorisés | Ecran.java | `ordre`, `servir`, `preparer` |
| Grand écran : dessin des pages, cadrage | Pages.java | `placer`, `vue` |
| Grand écran : page affichée par la télé ou le tableau | assets/ecran.html | JavaScript ES5 obligatoire (vieilles télés) |
| Grand écran : commande sur le téléphone | assets/appli.js | `V.ecran`, `dessinerEcran`, `ecGestes` |
| Mise en page « Lecture » : où couper ; dessin ; PDF enregistré | Decoupe.java ; Lecture.java ; PdfImages.java, `Ecran.exporter` | |
| Pavé tactile : gestes du téléphone, rejeu sur l'écran | `Ecran.geste` ; assets/appli.js `V.pave` ; assets/ecran.html `gesteDe` | un seul écran, le « chef », exécute les clics |
| Contrôle complet, côté téléphone | Commande.java (aiguillage), BluetoothClavier.java, Clavier.java (dispositions) ; assets/appli.js `V.total`, `V.ctl`, `ctGestes` | |
| Contrôle complet, côté écran | Cible.java (service d'accessibilité), assets/appli.js `V.recevoir` | inactif tant qu'il n'est pas activé dans les réglages |
| Liaison chiffrée entre les deux | Lien.java | Java pur ; nouvelle association seulement si la page de réception est ouverte |
| Télés Samsung par Wi-Fi | Samsung.java (liaison), TeleWifi.java (accords), assets/appli.js `V.wifi`, `WK` | touche = `W<télé>,KEY_…` |
| Serveur local et client réseau ; télés DLNA | Http.java ; Upnp.java | Java pur, essayés sans téléphone |
| PowerPoint et Word vers PDF | Convertir.java, outils/convertisseur | `npm install && node build.mjs` refait assets/conv/conv.js |
| Présentateur (diapo suivante, notes, volume) | assets/appli.js `V.pres`, `presMaj` ; Ecran.java `suivante`, `presentateur`, `volume2` ; Notes.java (notes PowerPoint, lues avant la conversion) | |
| Chrono et minuteur | Ecran.java `chrono` (état `ch` dans `commun`) ; assets/appli.js `V.chrono`, `chMaj` ; assets/ecran.html `chTic` | `t` : 0 coin, 1 grand, 2 caché |
| Presse-papiers partagé | Ecran.java `presse` (état `pp`) ; assets/appli.js `ppFeuille` ; assets/ecran.html `ouvrirPP` | le texte venu de l'écran est copié seul sur le téléphone |
| Logo d'accueil | assets/logos/ ; route `/logo/` (Ecran.java) ; pont `ecLogo` ; assets/appli.js `logoFeuille` ; assets/ecran.html `intro` | |
| Tuiles de l'onglet Écran | assets/appli.js `ecOutils` | rien qui soit déjà dans le tiroir |
| Notification et maintien en veille | EcranService.java | |
| Widget | Raccourcis.java, res/layout/raccourcis.xml | |
| Code texte vers durées infrarouges | cpp/infra.cpp | format des codes en tête de fichier |
| Bibliothèque des climatiseurs (ne pas modifier) | cpp/irremote/ | seul `IRsend_test.h` est à nous |
| Base de codes | assets/base/ | produite par `outils/base/construire.py` |
| Marques de clim et codes à essayer | outils/base/clims.py | `M`, `TOUS` |

## À chaque changement visible
Guide (`G`, dont « Nouveautés »), README, texte de version dans `.github/workflows/build.yml`.

## Vérifier
- `python3 outils/apercu.py` : parcourt l'appli dans Chromium, images dans /tmp/v. Autres fonctions : `#tirb` puis `[data-tf=…]`.
- `python3 outils/test_ecran/essai.py` : serveur, détection et télé simulée, page du grand écran dans Chromium.
- Branche `test/ecran...` : téléphone virtuel avec de vrais documents et une télé simulée, captures sur la branche `captures-ecran`.
- `outils/test_infra/essai.sh` : relit les signaux produits. Avec un fichier de codes en argument, contrôle la liste.

## Pièges
- Code lancé au démarrage : ce qu'il utilise doit être déclaré plus haut (`ONG`, `var CL`).
- `.sw` est l'interrupteur des programmes (div) ; les cases à cocher en interrupteur utilisent `label.opt`.
- `#ch` est l'identifiant du champ de `demander` dans appli.js : ne pas le réutiliser (le chrono du téléphone est `#chv`).
- Base irdb (probonopd) : licence avec obligations, ne pas l'ajouter. Le dossier CSV de Flipper-IRDB en vient et ses protocoles sont faux.
- Certaines clims ne reçoivent que les changements : toujours envoyer aussi l'état précédent (`Moteur.clim`).
- Un envoi infrarouge bloque : jamais sur le fil principal. Android refuse plus de 2 secondes.
- Grand écran : ne jamais prendre le verrou `rendu` en tenant celui d'`Ecran` (blocage). L'ordre est `rendu`, puis `Ecran`.
- PDF écrit par la page cachée : marges dans la règle CSS `@page`, jamais dans `PrintAttributes` (Android ne finit alors pas l'écriture).
- Rien n'est servi à un écran sans accord sur le téléphone ; la télé DLNA n'accède qu'avec le jeton et depuis son adresse.
- Vidéo dans le navigateur d'une télé : son lecteur n'envoie pas le cookie de la page. Le fichier se demande donc avec `?j=` (jeton de l'écran accepté, lié à son adresse).
- Aperçu vidéo du téléphone : `ecSuivre` et `ecCaler` (appli.js) ; la position ne doit jamais entrer dans le HTML de `dessinerEcran`, sinon la vidéo est recréée à chaque seconde.
- Clavier des télés Samsung : `clavierTele`, `wifiIme` (appli.js), `ecrire`, `valider`, `entendre` (Samsung.java). `SendInputString` porte le texte entier, pas la dernière lettre. Un fil lit la télé en continu : ne plus lire la prise ailleurs.
- Envoi direct automatique : `autoDirect` et `quitterDirect` (Ecran.java), réservé à un seul écran Samsung connecté par sa page ; un refus ramène au navigateur.
- Réception : sans types d'événements dans res/xml/cible.xml, Android ne dit pas quel champ est actif et le texte ne s'écrit pas. `uiautomator` coupe le service pendant un essai.
- Correctifs : le nouvel APK est reconstruit à l'octet près puis contrôlé par son empreinte ; en cas d'écart, téléchargement complet. `python3 outils/correctifs/correctifs.py essai ANCIEN.apk NOUVEAU.apk`, puis `java Correctif.java` (sans la ligne package) pour l'essayer sans téléphone.
- Atlas n'a pas de « version » GitHub : son APK est à la racine d'Atlas-Telechargement (`RACINES` dans correctifs.py, `racine` dans MisesAJour.java). Le catalogue fige le lien sur un envoi et l'empreinte est obligatoire.
- Le travail du catalogue ne doit jamais échouer (pas d'e-mail d'échec) : toute erreur est écrite dans le journal.
- `applicationId` reste `com.thousandlabs.sunnydeck` et la clé de signature ne change jamais.

## Publication
Envoi sur `main` : compile et publie. Branche `test/...` : compile sans publier.
