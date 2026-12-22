# Carte du code : Sunny Deck 2 (La Vigie et Log Pose)
Java simple, sans bibliothèque. Dossier `app/src/main/java/com/thousandlabs/vigie/`.

| Sujet | Fichier |
|---|---|
| Scène (ciel, vagues, bateau, textes) | Decor.java |
| Dessin des widgets, icônes météo | Cartes.java |
| Animation, diaporama, toucher | SceneView.java |
| Lancement pendant la charge / à la main / réglages rapides | VigieDream, VigieActivity, Tuile |
| Heure, batterie, musique | Infos.java |
| Météo | Meteo.java |
| Mise à jour des widgets | Widgets.java |
| Images importées | Images.java |
| Réglages et guide | MainActivity.java |

- `outils/tester.sh` dessine la scène et les widgets sur ordinateur (images dans /tmp/v).
- `CLE=... CLE_MDP=... outils/compiler.sh` produit un APK d'essai sans Gradle.
- Chaque envoi sur `main` compile et publie une version (GitHub Actions).
- Pièges : pas de lambda (l'outil dx ne les gère pas) ; ne rien préparer de lourd dans `onDraw` ; toujours signer avec la même clé.
- À chaque changement visible : guides de MainActivity (un par onglet) et README.
