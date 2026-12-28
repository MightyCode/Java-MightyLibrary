# Getting started

In this lesson you make a small game with the library, from an empty folder to a jar you can share. You follow the
pages in order; each one ends with a link to the next.

The game is **Coin Collector**: you move a square with the arrow keys and collect coins; each coin adds one point to
the score shown at the top left. It only uses shapes and the engine's font, so it needs no image or sound file.

The lesson has four steps:

1. [Create a game](create-a-game.md): the project, a scene, the keyboard and the score.
2. [Test your game](test-your-game.md): a test that runs the scene in a hidden window.
3. [Use the debug console](debug-console.md): open the console in the game and type commands.
4. [Share your game](share-your-game.md): a folder with its own Java, that the player only starts.

The code you see is the code of a real project, `manual/getting-started/` in the repository of the engine. The build
of the engine compiles it and runs its test, so the lesson stays right when the engine changes.

## What you need

- A **JDK 21** to build the engine. Your game itself compiles for Java 11 and runs on Java 11 or later.
- **Maven** 3 (`mvn` in your path).
- **Git**, to get the engine.
- A graphics card or driver with **OpenGL 3.3**.

## Get the engine

Your game depends on the engine through Maven. Clone the repository of the engine and install it in your local Maven
repository (`~/.m2/repository`), where your project finds it:

```bash
git clone https://github.com/MightyCode/Java-MightyLibrary.git
cd Java-MightyLibrary
mvn install -DskipTests
```

`-DskipTests` skips the tests of the engine: they take a few minutes and open hidden windows. Run the same command
again after you update the engine (`git pull`), so that your game uses the new version.

!!! note "Until the engine is published"
    The engine is not on a public Maven repository yet, so you build it yourself. Once it is published, your project
    will download it like any other dependency and this step will go away.

Next: [create a game](create-a-game.md).
