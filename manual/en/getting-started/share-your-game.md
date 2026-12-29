# Share your game

On this page you build the folder you give to your players: an executable, your game, the engine, and the Java that runs
them. The player unpacks it and starts the executable, without installing Java or anything else.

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

## Build the folder

```bash
mvn package -P game-folder
```

Maven runs the tests, then writes in `target/`:

- `game-folder/out/coin-collector/`: the folder of your game, to try it at once;
- `coin-collector-1.0-SNAPSHOT-windows-x64.zip` (`-linux-x64.tar.gz` on Linux): the same folder in one file, to share.

On Windows the folder holds:

| In the folder | What it is |
|---|---|
| `coin-collector.exe` | what the player starts |
| `app/` | your jar, the engine and each library, in separate jars |
| `runtime/` | the parts of Java the game needs, about 45 MB once unpacked |

On Linux the executable is `bin/coin-collector`, the rest is in `lib/`.

The folder runs on the system that built it: build on Windows for Windows, on Linux for Linux. There is no folder for macOS
yet. The build needs a complete JDK 16 or later, the JDK 21 of this lesson does.

The libraries stay in separate jars on purpose: the license of some of them (LGPL) asks that the player can replace them.
The licenses of Java itself are in `runtime/legal`.

### Name, icon and other files

Everything has a default, and changes in your project:

- **The name** of the executable and of the folder is the `<name>` of your pom, or its `artifactId`. The property
  `mightylib.package.name` gives another one.
- **The icon** is the file `src/main/package/icon.ico` on Windows, `src/main/package/icon.png` on Linux. Without it, the
  executable has the icon of Java. The repository of the engine has a tool that makes both from a square pixel art image,
  enlarged without blur: `python tools/make_icon.py icon.png <your game>/src/main/package`. Give it a 16 pixels image
  too (`icon.png icon16.png`), and the small icons of Windows are yours instead of a reduced one.
- **Other files**, such as a readme or the licenses of your music: put them in `src/main/package/files/`, they are copied
  next to the executable.

```xml
<properties>
    <mightylib.package.name>Coin Collector</mightylib.package.name>
    <!-- Only if the game uses modules of Java that the engine does not -->
    <mightylib.package.extraModules>jdk.localedata</mightylib.package.extraModules>
    <!-- Options of the JVM -->
    <mightylib.package.jvmOptions>-Xmx1g</mightylib.package.jvmOptions>
</properties>
```

The files your game reads (images, sounds, maps) must be in its jar, under
`src/main/resources/assets/<your namespace>/`: a folder read from the place the game starts in is not delivered.

### Where the game writes

A delivered game may be in a folder where it cannot write, and an update replaces its folder. Its log, its screenshots, its
options and its saves therefore go in the folder of the system for the player:

| System | Folder |
|---|---|
| Windows | `%APPDATA%\Coin Collector` |
| Linux | `~/.local/share/Coin Collector` (or in `$XDG_DATA_HOME`) |

The name is the one you gave to [[api:EngineConfig#setProjectName|setProjectName]]. To choose it apart, call
[[api:EngineConfig#setPlayerFolderName|setPlayerFolderName]], and never change it after the release: the game would no
longer find the saves of its players. During the development nothing changes, the game writes in `data/`.

### When the game fails

A delivered game has no console: if it cannot start, or stops because of an error, a message box tells the player, with
the path of the log to send you. To write this message yourself, in the language of the player for example, give your own
handler to [[api:EngineConfig#setFailureHandler|setFailureHandler]]: it receives an [[api:EngineFailure]] once the
windows are closed.

If you turned on the recording of the scenes for your testers, the message also gives the file of the run that failed:
play it again on your computer to see the same error ([Replays](../guides/replays.md)).

During the development there is no box and no call. Start the game with `-Dmightylib.errorDialog=true` to see it.

### Try it as a player

Unpack the archive on a computer without Java, or at least in another folder than your project, and start the executable.
Windows may warn that the program comes from an unknown publisher: it is not signed.

## itch.io and Steam

Both take the folder as it is, without an installer:

- **itch.io**: upload the archive of each system and tick this system. The itch app unpacks it and starts the executable.
- **Steam**: give the folder (not the archive) as the content of the depot of the system, and the path of the executable
  as the launch option.

## Only a jar, for players who have Java

`mvn package`, without the profile, writes two jars in `target/`:

- `coin-collector-1.0-SNAPSHOT.jar`: your classes only;
- `coin-collector-1.0-SNAPSHOT-jar-with-dependencies.jar`: your classes, the engine and every library, with the
  class to start (`mightylib.mainClass`) written in it. This is the one you share.

Start it from any folder:

```bash
java -jar target/coin-collector-1.0-SNAPSHOT-jar-with-dependencies.jar
```

The player needs Java 11 or later. Such a game writes in a folder `data/` of the folder it starts from, and shows no
message box, as during the development. To have both, start it as a delivered game:
`java -Dmightylib.packaged=true -jar …`.

### A jar for every system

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
