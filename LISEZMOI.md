# Forme Liquide (NeoForge, Minecraft 1.21.1)

Touche **R** (modifiable dans les contrôles) : se liquéfier, puis reprendre forme.

Touche **G** : activer ou couper la semi-liquéfaction. Le corps reste humain, mais :
- un coup ou un projectile liquéfie la zone touchée, qui se reconstitue (30 % de dégâts en moins) ;
- après une chute de plus de 15 blocs les pieds se liquéfient ; au-delà de 30, les jambes éclatent en flaque puis se reforment ;
- dans l'eau, les parties immergées deviennent une masse d'eau informe et on nage 80 % plus vite.
Passez en troisième personne (F5) pour voir les effets sur votre personnage.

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
