# Share your game

On this page you build one jar that contains your game, the engine and their libraries, and you start it with Java
alone, as a player would.

## Switch to `RELEASE`

Before you share the game, remove the console: in `Main.createConfig`, replace `EEngineMode.DEBUG` by
`EEngineMode.RELEASE`, or remove the call to `setMode` (`RELEASE` is the default). See
[the console page](debug-console.md#turn-it-on).

## The version of your game

The version is the `<version>` of your pom: `1.0-SNAPSHOT` while you develop, where `-SNAPSHOT` means "not finished yet".
For the version you share, remove the suffix (`1.0`), then go on with the next one (`1.1-SNAPSHOT`).

The game reads it with [[api:Engine#projectVersion|engine().projectVersion()]], a [[api:ProjectVersion]]:

- [[api:ProjectVersion#release|release()]] is the text for the player, without `-SNAPSHOT`: put it in a corner of the title
  screen;
- [[api:ProjectVersion#full|full()]] is the whole text, for a save or a report of a bug.

The first line of the log gives it too, with the versions of the engine and of Java: ask for this line when a player
reports a problem.

If the log warns that the version "was not replaced by the build", your IDE copied `game.properties` without its version:
reload the Maven projects (*Reload All Maven Projects* in IntelliJ), then build again.

A pom that does not have `mightylib-game-parent` as its parent, or that declares its own `<resources>`, needs the file
of the first page, `src/main/resources/META-INF/mightylib/game.properties` with its line `version=@project.version@`,
and these two resources in its `<build>`. Only this file is changed by the build, the others are copied as they are:

```xml
<resources>
    <resource>
        <directory>src/main/resources</directory>
        <filtering>true</filtering>
        <includes>
            <include>META-INF/mightylib/game.properties</include>
        </includes>
    </resource>
    <resource>
        <directory>src/main/resources</directory>
        <excludes>
            <exclude>META-INF/mightylib/game.properties</exclude>
        </excludes>
    </resource>
</resources>
```

A game built without Maven gives its version itself, with
[[api:EngineConfig#setProjectVersion|setProjectVersion]].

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
