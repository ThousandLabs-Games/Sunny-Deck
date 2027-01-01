# Sunny Deck

Télécommande infrarouge universelle et boîte à outils de classe pour Android, par **Thousand Labs Games**. Quatre onglets : Télécommande, Écran, Classe et Outils. La télécommande demande un téléphone équipé d'un émetteur infrarouge.

- **20 types d'appareils** : télévisions, climatiseurs, ventilateurs, décodeurs, projecteurs, amplis, lampes…
- **Recherche du bon code** : manuelle, ou automatique toutes les 2 secondes, même si la marque est inconnue.
- **Vrai écran de climatiseur** : température, modes, ventilation, volets et options connus pour chaque modèle de code.
- **Séquences**, **programmes horaires**, **widget** de huit raccourcis, touches de volume du téléphone.
- **Grand écran** : PDF, PowerPoint, Word, photos, vidéos, musiques et planches affichés sur une télé (DLNA), un tableau interactif ou un ordinateur (navigateur), sans rien y installer. Les vidéos passent par le lecteur de la télé quand elle l'accepte, et le clavier du téléphone écrit sur les télés Samsung. La vidéo en cours se voit aussi sur le téléphone, et un bouton masque le grand écran. Tableau blanc, crayon, pointeur, deux pages côte à côte. Mode Lecture : texte agrandi et pages coupées au format de l'écran, enregistrable en PDF. Pavé tactile, dessin et clavier depuis le téléphone.
- **Pour présenter** : mode présentateur (diapositive suivante, notes du PowerPoint, chrono, touches de volume pour tourner les pages), chrono ou minuteur affiché sur l'écran, presse-papiers partagé dans les deux sens, logo Thousand Labs, Sunny Deck ou Jolly Roger affiché quand un écran se connecte.
- **Contrôle complet** d'un tableau ou d'un ordinateur : souris, clavier, présentation et son. Par Bluetooth sans rien installer, ou par Wi-Fi chiffré avec Sunny Deck installé sur l'écran Android.
- **Télés Samsung par Wi-Fi** (2016 et après) : toutes les touches sans viser, et ouverture de la page grand écran sans adresse à taper.
- **Classe** : fichiers partagés aux élèves par QR code, sondage en direct avec résultats sur le grand écran, quiz chronométré avec classement, questions anonymes des élèves, tirage au sort (noms, groupes, nombres), appel avec relevé à partager.
- **Outils** : transfert de fichiers entre le téléphone et un ordinateur par Wi-Fi, données consommées par chaque appli.
- **Commandes d'Atlas** : l'assistant de Thousand Labs, [Atlas](https://github.com/ThousandLabs-Games/Atlas-Telechargement), commande la clim, la télé, le grand écran, le minuteur, la classe et l'ordinateur. La porte vérifie sa signature, n'accepte que des actions connues, et se ferme avec un interrupteur. Depuis la 3.11, Atlas dessine aussi sur la page du grand écran : objets et schémas de cours, tracés peu à peu.
- **Import** de fichiers `.ir` (format Flipper Zero) et sauvegarde des réglages.

Télécharger : [SunnyDeck.apk](https://github.com/ThousandLabs-Games/Sunny-Deck/releases/latest/download/SunnyDeck.apk) · Site : https://thousandlabs-games.github.io

- **Applis** : la bibliothèque de toutes les applis Android Thousand Labs publiées sur GitHub, nouvelles applis comprises. Tout se met à jour en un geste, et seule la partie modifiée est téléchargée quand c'est possible (correctifs préparés toutes les 15 minutes par `.github/workflows/catalogue.yml`).

Internet ne sert qu'à chercher ces mises à jour sur GitHub. L'affichage sur grand écran, le partage à la classe et le transfert Wi-Fi restent sur le réseau local ; chaque écran et chaque ordinateur doit être autorisé sur le téléphone, et les élèves entrent par le QR code. Les données mobiles par appli sont lues sur le téléphone seulement. Aucune donnée n'est envoyée.

## Sources et licences
- Codes : [Flipper-IRDB](https://github.com/Lucaslhm/Flipper-IRDB) (CC0 1.0), sans son dossier `_Converted_/CSV`.
- Climatiseurs : [IRremoteESP8266](https://github.com/crankyoldgit/IRremoteESP8266) (LGPL 2.1), dans `app/src/main/cpp/irremote`. Seul `IRsend_test.h` est de nous.
- PowerPoint : [pptx-renderer](https://github.com/aiden0z/pptx-renderer) (Apache 2.0). Word : [docx-preview](https://github.com/VolodymyrBaydalka/docxjs) (Apache 2.0). Archives : [JSZip](https://stuk.github.io/jszip/) (MIT). Graphiques : [Apache ECharts](https://echarts.apache.org) (Apache 2.0).
- Polices des documents : Carlito, Caladea et Liberation (OFL 1.1), textes dans `app/src/main/assets/licences`.
- Icônes [Lucide](https://lucide.dev) (ISC). QR codes : [qrcode-generator](https://github.com/kazuhikoarase/qrcode-generator) (MIT). Police Lilita One (OFL).

## Anciennes versions
La version 2 (La Vigie et Log Pose) est conservée dans la branche [`archive/la-vigie-log-pose`](https://github.com/ThousandLabs-Games/Sunny-Deck/tree/archive/la-vigie-log-pose).
