# Create a game

On this page you create the Maven project of the game, open a window with a scene, move a square with the keyboard,
then add the coins and the score.

## The project

Create a folder `coin-collector` with these files (the test comes on the next page):

```text
coin-collector/
├── pom.xml
└── src/
    ├── main/java/
    │   ├── module-info.java
    │   └── com/example/coins/
    │       ├── Main.java
    │       └── CoinScene.java
    ├── main/resources/META-INF/mightylib/
    │   └── game.properties
    └── test/java/com/example/coins/
        └── CoinSceneTest.java
```

### `pom.xml`

[[example:pom.xml]]

The parent `mightylib-game-parent` does the work that every game needs, so your pom stays short:

- it adds the native libraries of LWJGL for your system (OpenGL, GLFW, OpenAL…);
- it starts the game with `mvn exec:java` and builds a jar that contains everything, both from the class named by
  `mightylib.mainClass`;
- it adds the test kit of the engine to your tests, never to your game.

The empty `relativePath` tells Maven to take the parent from your local repository, where `mvn install` put it.
The version of the parent is the version of the engine; the version of `mightylib` comes from it.

### `game.properties`

[[example:getting-started/src/main/resources/META-INF/mightylib/game.properties]]

This single line, copied as it is, tells the game its own version: when it builds the game, the parent writes the
`<version>` of your pom in place of `@project.version@`. The version is then written in one place, the pom. The first line
of the log shows it, and [[api:Engine#projectVersion|engine().projectVersion()]] gives it to your scenes
(see [The version of your game](share-your-game.md#the-version-of-your-game)).

### `module-info.java`

[[example:getting-started/src/main/java/module-info.java]]

The game is a Java module that reads the engine. The compiler then only lets you use the public API of the engine:
its internal packages stay out of reach, so a new version of the engine cannot break your game through them. The
engine brings the libraries its API uses with it: JOML for the vectors, GLFW for the key codes.

### `Main.java`

[[example:Main]]

[[api:MainLoop#run]] opens the window, runs the game until the window closes, then returns the exit code.
Stopping the program from outside (Ctrl+C in its terminal, the end of the session) also closes the game properly: the
files of the player being written are finished first.
[[api:EngineConfig]] holds the settings of the game: its name, the size of its window and the scene it starts with.
`createConfig` is a method of its own because the test of the next page uses the same settings. The `DEBUG` mode
comes back on the page about the console.

To give your window an icon, put a PNG image in a folder named `icon` of your resources
(`src/main/resources/assets/coins/icon/icon.png`, or `resources/icon/icon.png` beside your jar), 32 x 32 pixels for
example, and add its name without extension to the settings:
[[api:EngineConfig#setIconName|setIconName("icon")]]. The window opens with it: the engine reads it first, no batch has
to load it. The system shows an icon at several sizes: draw the small ones yourself to keep pixel art sharp, and name
them all, `setIconName("icon16", "icon")`. Windows icons (`.ico`) are not read: export yours as a PNG.

## A scene

A scene is what the engine runs and draws: a menu, a level, a game over screen. You extend [[api:Scene]] and
override three methods:

- `launch` runs once, when the scene is ready: it creates what the scene shows;
- `update` runs at each tick of the game (60 per second by default): it moves things;
- `display` runs at each frame: it draws.

Create `CoinScene.java` with the class `public class CoinScene extends Scene`, and put these fields in it:

[[example:CoinScene#scene-fields]]

Then its `launch` method, which creates the player's square:

[[example:CoinScene#scene-launch]]

[[api:RectangleRenderer]] draws a rectangle; [[api:EngineResources#COLOR_SHAPE_2D]] is the shader of the engine
that fills it with one color. Positions and sizes are in pixels; the position of a rectangle is its top left corner.
[[api:Scene#addDisplayable]] hands the square to the scene: `super.display()` draws it, and the scene releases it
when it ends, so you never free it yourself.

Then its `display` method:

[[example:CoinScene#scene-display]]

The scene draws into its own picture: `setVirtualScene` starts it, `clear` fills it with the clear color,
`super.display()` draws what you added, and `setAndDisplayRealScene` shows the picture in the window.

Your IDE adds the imports; the whole file is at the end of this page. Run the game from the folder of the project:

```bash
mvn exec:java
```

A window opens with an orange square on a dark blue background. Close the window to stop the game.

## Move with the keyboard

Add the speed of the player to the fields:

[[example:CoinScene#keyboard-fields]]

Override `update`: call `super.update()` first (it updates what the scene holds), then read the arrow keys:

[[example:CoinScene#keyboard]]

Add the method that gives the size of the window:

[[example:CoinScene#keyboard-size]]

[[api:KeyboardManager#getKeyState]] tells whether a key is held down. Keys are named by their GLFW codes
(`GLFW_KEY_LEFT`…), imported from `org.lwjgl.glfw.GLFW`. The arrow keys are at the same place on every keyboard
layout, unlike letters such as W A S D.

[[api:GameTime#DeltaTime]] is the time of one tick, in seconds: a speed in pixels per second times this time gives
the distance of the tick, so the square moves at the same speed whatever the number of ticks per second.

Run the game again: the arrows move the square, which stops at the edges of the window.

## Coins and score

Add the fields of the coin and of the score:

[[example:CoinScene#score-fields]]

At the end of `launch`, create the coin and the text of the score:

[[example:CoinScene#score-launch]]

At the end of `update`, collect the coin when the square touches it:

[[example:CoinScene#score-update]]

And add the methods that move the coin to a new place, never on the square (which would give a point for free), and
tell whether the square touches it:

[[example:CoinScene#score-coin]]

[[api:CircleRenderer]] draws a circle around its position. [[api:Text]] draws text with a font;
[[api:EngineResources#DEFAULT_FONT]] is the font that comes with the engine. Its reference `LeftUp` puts the top left
corner of the text at its position. The coin is touched when the distance between the centers is smaller than the
sum of the half side of the square and the radius of the coin: a simple test, close enough for a small game.

Run the game: collect coins, the score goes up.

## The whole scene

[[example:CoinScene]]

The method `playerPosition` at the end is for the test of the next page.

Next: [test your game](test-your-game.md).
