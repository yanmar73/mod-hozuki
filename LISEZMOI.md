# Forme Liquide (NeoForge, Minecraft 1.21.1)

Touche **R** (modifiable dans les contrôles) : se liquéfier, puis reprendre forme.

## Compiler
Il faut Java 21 et une connexion internet. Le projet ne contient pas le « Gradle wrapper » :
1. Téléchargez le gabarit officiel `MDK-1.21.1-ModDevGradle` (GitHub, compte NeoForgeMDKs).
2. Copiez-y le dossier `src` de ce projet à la place du sien, ainsi que `build.gradle` et `settings.gradle`.
3. Supprimez son dossier `src/main/templates` s'il existe (le fichier du mod est déjà dans `src/main/resources`).
4. Lancez `gradlew build` (Windows) ou `./gradlew build`. Le mod est dans `build/libs/`.
`gradlew runClient` lance le jeu avec le mod.

## Réglages de l'animation
- Durées : `LiquidState.java` (`LIQUEFY_TICKS`, `REFORM_TICKS`, 20 ticks = 1 s).
- Forme et mouvement de l'eau : `client/WaterShape.java`.
- Couleur, transparence, reflets, gouttes : `client/WaterStyle.java`.
- Finesse de la surface : `CELL` dans `client/WaterMesh.java`.
- Veines de lumière : `assets/aquaform/textures/entity/liquid.png`.
