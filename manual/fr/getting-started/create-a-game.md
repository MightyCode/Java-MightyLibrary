---
translation_of: 72d915154321
---

# Créer un jeu

Sur cette page, vous créez le projet Maven du jeu, ouvrez une fenêtre avec une scène, déplacez un carré au clavier,
puis ajoutez les pièces et le score.

## Le projet

Créez un dossier `coin-collector` avec ces fichiers (le test vient à la page suivante) :

```text
coin-collector/
├── pom.xml
└── src/
    ├── main/java/
    │   ├── module-info.java
    │   └── com/example/coins/
    │       ├── Main.java
    │       └── CoinScene.java
    └── test/java/com/example/coins/
        └── CoinSceneTest.java
```

### `pom.xml`

[[example:pom.xml]]

Le parent `mightylib-game-parent` fait le travail dont tout jeu a besoin, si bien que votre pom reste court :

- il ajoute les bibliothèques natives de LWJGL de votre système (OpenGL, GLFW, OpenAL…) ;
- il lance le jeu avec `mvn exec:java` et construit un jar qui contient tout, les deux à partir de la classe nommée
  par `mightylib.mainClass` ;
- il ajoute le kit de test du moteur à vos tests, jamais à votre jeu.

Le `relativePath` vide dit à Maven de prendre le parent dans votre dépôt local, où `mvn install` l'a mis. La version
du parent est celle du moteur ; la version de `mightylib` vient de lui.

### `module-info.java`

[[example:getting-started/src/main/java/module-info.java]]

Le jeu est un module Java qui lit le moteur. Le compilateur ne vous laisse alors utiliser que l'API publique du
moteur : ses packages internes restent hors d'atteinte, et une nouvelle version du moteur ne peut pas casser votre jeu
par eux. Le moteur apporte avec lui les bibliothèques que son API utilise : JOML pour les vecteurs, GLFW pour les
codes des touches.

### `Main.java`

[[example:Main]]

[[api:MainLoop#run]] ouvre la fenêtre, fait tourner le jeu jusqu'à la fermeture de la fenêtre, puis rend le code de
sortie. [[api:EngineConfig]] contient les réglages du jeu : son nom, la taille de sa fenêtre et la scène par laquelle
il commence. `createConfig` est une méthode à part parce que le test de la page suivante utilise les mêmes réglages.
Le mode `DEBUG` revient sur la page de la console.

## Une scène

Une scène est ce que le moteur fait tourner et dessine : un menu, un niveau, un écran de fin de partie. Vous héritez
de [[api:Scene]] et redéfinissez trois méthodes :

- `launch` s'exécute une fois, quand la scène est prête : elle crée ce que la scène montre ;
- `update` s'exécute à chaque tick du jeu (60 par seconde par défaut) : elle fait bouger les choses ;
- `display` s'exécute à chaque image : elle dessine.

Créez `CoinScene.java` avec la classe `public class CoinScene extends Scene`, et mettez-y ces champs :

[[example:CoinScene#scene-fields]]

Puis sa méthode `launch`, qui crée le carré du joueur :

[[example:CoinScene#scene-launch]]

[[api:RectangleRenderer]] dessine un rectangle ; [[api:EngineResources#COLOR_SHAPE_2D]] est le shader du moteur qui
le remplit d'une couleur. Les positions et les tailles sont en pixels ; la position d'un rectangle est son coin en
haut à gauche. [[api:Scene#addDisplayable]] confie le carré à la scène : `super.display()` le dessine, et la scène le
libère quand elle se termine, vous ne le libérez donc jamais vous-même.

Puis sa méthode `display` :

[[example:CoinScene#scene-display]]

La scène dessine dans sa propre image : `setVirtualScene` la commence, `clear` la remplit de la couleur de fond,
`super.display()` dessine ce que vous avez ajouté, et `setAndDisplayRealScene` montre l'image dans la fenêtre.

Votre IDE ajoute les imports ; le fichier entier est à la fin de cette page. Lancez le jeu depuis le dossier du
projet :

```bash
mvn exec:java
```

Une fenêtre s'ouvre avec un carré orange sur un fond bleu foncé. Fermez la fenêtre pour arrêter le jeu.

## Bouger au clavier

Ajoutez la vitesse du joueur aux champs :

[[example:CoinScene#keyboard-fields]]

Redéfinissez `update` : appelez d'abord `super.update()` (il met à jour ce que la scène contient), puis lisez les
flèches :

[[example:CoinScene#keyboard]]

Ajoutez la méthode qui donne la taille de la fenêtre :

[[example:CoinScene#keyboard-size]]

[[api:KeyboardManager#getKeyState]] dit si une touche est enfoncée. Les touches sont nommées par leurs codes GLFW
(`GLFW_KEY_LEFT`…), importés de `org.lwjgl.glfw.GLFW`. Les flèches sont à la même place sur toutes les dispositions
de clavier, contrairement à des lettres comme Z Q S D.

[[api:GameTime#DeltaTime]] est la durée d'un tick, en secondes : une vitesse en pixels par seconde multipliée par
cette durée donne la distance du tick, si bien que le carré se déplace à la même vitesse quel que soit le nombre de
ticks par seconde.

Relancez le jeu : les flèches déplacent le carré, qui s'arrête aux bords de la fenêtre.

## Pièces et score

Ajoutez les champs de la pièce et du score :

[[example:CoinScene#score-fields]]

À la fin de `launch`, créez la pièce et le texte du score :

[[example:CoinScene#score-launch]]

À la fin d'`update`, ramassez la pièce quand le carré la touche :

[[example:CoinScene#score-update]]

Et ajoutez les méthodes qui déplacent la pièce à un nouvel endroit, jamais sur le carré (ce qui donnerait un point
gratuit), et qui disent si le carré la touche :

[[example:CoinScene#score-coin]]

[[api:CircleRenderer]] dessine un cercle autour de sa position. [[api:Text]] dessine du texte avec une police ;
[[api:EngineResources#DEFAULT_FONT]] est la police fournie avec le moteur. Sa référence `LeftUp` place le coin en haut
à gauche du texte à sa position. La pièce est touchée quand la distance entre les centres est plus petite que la somme
du demi-côté du carré et du rayon de la pièce : un test simple, assez juste pour un petit jeu.

Lancez le jeu : ramassez des pièces, le score monte.

## La scène entière

[[example:CoinScene]]

La méthode `playerPosition` à la fin sert au test de la page suivante.

Suite : [tester votre jeu](test-your-game.md).
