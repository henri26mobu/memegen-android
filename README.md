# memegen-android

Version Android (Kotlin) de [memegen](https://github.com/henri26mobu/memegen), le générateur de mèmes de bureau en Rust. Aucune dépendance (ni AndroidX, ni Compose), aucune permission, 100 % hors ligne. APK d'environ 750 Ko, dont 1,2 Mo de polices compressées.

## Fonctions

- Image de fond : ouvrir, coller depuis le presse-papiers, ou partager une image vers l'app depuis la Galerie. Les 30 dernières sont gardées dans « Récentes ».
- Textes : toucher pour sélectionner, glisser pour déplacer, poignée bleue pour redimensionner. Taille ajustée automatiquement dans la zone, contour, 6 couleurs, majuscules, 4 polices (Anton, Sans gras, Serif gras, Mono gras).
- Bandeau blanc d'un seul côté (haut, bas, gauche, droite), épaisseur réglable, avec une zone de texte noire prête à remplir.
- Stickers (images posées sous les textes).
- Calques : masquer, verrouiller, réordonner, tout effacer.
- Filtres sur l'image de fond : luminosité, contraste, saturation, teinte, flou, 5 presets (Aucun, Noir, Fané, Vapor, Deep fry).
- Annuler / rétablir (50 pas).
- Export PNG, JPG ou WebP, taille normale ou ×2 (plafond 4096 px), dans `Pictures/Memegen`, avec partage.

## Différences avec la version Rust

- Flou approché par réduction / agrandissement (pas un vrai gaussien).
- Photos et stickers limités à 2048 / 1024 px de plus grand côté à l'ouverture (mémoire), donc pas d'export ×4.
- Les images récentes sont enregistrées en JPEG : la transparence d'un PNG est perdue.
- Pas de thème clair, pas de zoom.

## Build

Prérequis : JDK 17 et SDK Android (compileSdk 35, minSdk 29).

```
./gradlew testReleaseUnitTest assembleRelease
```

L'APK est dans `app/build/outputs/apk/release/`. GitHub Actions lance les tests, compile l'APK et publie une release à chaque push sur `main` (hors `.md`). Le tag est `v<versionName>.<n° de run>`.

L'APK est signé avec la clé debug, régénérée à chaque build CI : désinstaller avant de réinstaller. À remplacer par une clé fixe avant toute publication sur le Play Store.

## À tester sur téléphone

Seuls la compilation et 9 tests JVM (géométrie du bandeau, matrice des filtres, retour à la ligne, ajustement du texte) ont été exécutés. Rien n'a été lancé sur un appareil :

- [ ] L'app démarre, les polices se chargent, l'aperçu s'affiche
- [ ] Toucher / glisser / poignée sur textes et stickers, sans conflit avec le défilement
- [ ] Saisie du texte : clavier, redimensionnement de l'écran (`adjustResize`), annuler / rétablir après saisie
- [ ] Ouvrir une photo (rotation EXIF correcte), coller, partager vers l'app, sticker PNG transparent
- [ ] Rendu du texte : retour à la ligne, contour, position dans le bandeau
- [ ] Filtres : rendu proche de la version Rust, flou, performance sur une photo de 2048 px
- [ ] Export PNG / JPG / WebP, normal et ×2, dans la Galerie, et partage
- [ ] Récentes : miniatures, réouverture

## Polices et licence

Anton (SIL Open Font License), Liberation Sans / Serif / Mono (SIL Open Font License), reprises de memegen. Licence du code : à choisir (celle de memegen est « À définir »).
