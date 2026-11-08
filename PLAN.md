# Plan : memegen en version Android (Kotlin)

Créé le 2026-11-09. **À décider** : rien n'est commencé.

## Faisabilité
Oui. Le code Rust ne fait que 841 lignes (`main.rs` 508, `render.rs` 118, `filters.rs` 76, `model.rs` 70, `gallery.rs` 69). Estimation du portage : 1 000 à 1 500 lignes de Kotlin (estimation sur la taille des fichiers, `main.rs` et `render.rs` pas encore lus).

## Ce qui se porte tel quel
- Logique de rendu (`render.rs`), filtres (`filters.rs`) et modèle de données (`model.rs`).
- Polices : Anton (SIL OFL), Liberation Sans / Serif / Mono.

## Ce qui change
- **Rendu** : filtres (luminosité, contraste, saturation, teinte, flou) dans un shader OpenGL (approche d'Émulsion) ; texte, bandeau blanc et stickers avec `Canvas` / `Paint` ; export PNG / JPG / WebP avec `Bitmap.compress`.
- **Interface** : déplacer / redimensionner les textes au doigt, pincer pour les stickers. Clic, glisser-déposer et `Ctrl+V` remplacés par le sélecteur de photos, le menu Partager et le presse-papiers.
- **Annuler / rétablir** : pile de 50 pas à refaire.
- **Galerie des récents** : images dans le stockage de l'app + index JSON.

## APK et CI
- Même squelette qu'Émulsion : Kotlin sans dépendance, workflow GitHub Actions qui compile l'APK et publie une release à chaque push sur `main` (hors `.md`).
- Play Store : AAB, clé de signature fixe (secrets GitHub), Play App Signing.

## Choix à faire
- [ ] **Où** : nouveau dépôt `memegen-android` (recommandé) ou dans `memegen`.
- [ ] **Interface** : Views en code comme Émulsion (recommandé, zéro dépendance) ou Jetpack Compose comme DocScan.
- [ ] **Licence** : actuellement « À définir » (README). À choisir avant toute publication, vérifier les polices.

## Étapes
1. Lire `main.rs` et `render.rs`.
2. Squelette Gradle + CI (copie d'Émulsion).
3. Fond + zones de texte + export PNG.
4. Bandeau, stickers, calques.
5. Filtres (shader) et presets.
6. Annuler / rétablir, galerie, partage.
7. README avec la liste « À tester sur téléphone ».

## Rappels
- Rien n'est testé sur appareil tant qu'aucun téléphone n'est branché en débogage USB.
- Voir aussi `~/Work/emulsion-kotlin/PLAN-GOOGLE-PLAY.md` pour la publication.
