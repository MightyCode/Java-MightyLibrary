# Share your game

On this page you build one jar that contains your game, the engine and their libraries, and you start it with Java
alone, as a player would.

## Switch to `RELEASE`

Before you share the game, remove the console: in `Main.createConfig`, replace `EEngineMode.DEBUG` by
`EEngineMode.RELEASE`, or remove the call to `setMode` (`RELEASE` is the default). See
[the console page](debug-console.md#turn-it-on).

## Build the jar

```bash
mvn package
```

Maven runs the tests, then writes two jars in `target/`:

- `coin-collector-1.0-SNAPSHOT.jar`: your classes only;
- `coin-collector-1.0-SNAPSHOT-jar-with-dependencies.jar`: your classes, the engine and every library, with the
  class to start (`mightylib.mainClass`) written in it. This is the one you share.

Start it from any folder:

```bash
java -jar target/coin-collector-1.0-SNAPSHOT-jar-with-dependencies.jar
```

The player needs Java 11 or later, nothing else. The game writes its data (its log, its screenshots) in a folder
`data/` of the folder it starts from.

## Other systems

By default the jar only contains the native libraries of your system: a jar built on Windows runs on Windows. The
profile `all-natives` puts those of every system the engine supports in the jar (Windows, Linux and macOS, x64 and
ARM), so the same jar runs everywhere, at the price of a bigger file:

```bash
mvn package -P all-natives
```

On macOS, GLFW needs the first thread of the program: start the jar with
`java -XstartOnFirstThread -jar …`. macOS is not tested yet.

## Where to go next

Your game works, is tested and can be shared. To go further:

- [Concepts](../concepts/index.md): how the engine works, and why.
- [Guides](../guides/index.md): precise tasks with what the engine already provides.
- [Reference](../reference/index.md): the API, the commands of the console.
