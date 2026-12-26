# Test your game

On this page you write a test that starts the game's scene, presses a key and checks what happened, then you run it
with Maven. A test like this one catches a scene that no longer starts, or a control that no longer works, without
playing the game by hand.

## The test

Create `src/test/java/com/example/coins/CoinSceneTest.java`:

[[example:CoinSceneTest]]

The annotation [[api:MightySceneTest]] comes from the test kit of the engine, which the parent pom adds to your
tests. It starts the engine with the settings that `config` gives (here those of your game, through
`Main.createConfig`), in a hidden window: no window shows up while the tests run. Each test method receives a [[api:SceneRunner]], which drives the game:

- `start(CoinScene::new)` changes to your scene, and `untilLoaded()` waits until it is launched;
- `key(GLFW_KEY_RIGHT, 10)` holds the right arrow during the next 10 ticks, and `frames(10)` runs 10 ticks and
  frames of the game;
- `ticks(600)` runs 600 ticks without drawing anything: for the long waits of a test that checks rules. A machine
  without graphics card, such as the one of a continuous integration, draws each pixel with its processor, and a whole
  game drawn there takes minutes. Call `frames(1)` before you look at what is on the screen;
- `scene()` is the current scene, here your `CoinScene`.

The time of the game is driven by the test, not by the clock of the machine: each tick lasts the same, so the test
gives the same result on a fast machine and on a slow one. Each test starts on an empty scene, with no key held and
the time of the game running at its normal speed, whatever the previous test left (a pause, a slow motion). The music
is stopped between two tests too: in your game it goes on from a scene to the next, but a test that leaves one playing
has no leak and the next test does not hear it.

The test reads the position of the player through `playerPosition()`, a method without `public`: the test is in the
same package as the scene, so it can call it, and the rest of your game cannot.

The kit also checks the engine for you: the test fails when the engine logs an error, or when the scene leaves an
OpenGL object behind once it ends (a leak).

## Run the tests

```bash
mvn test
```

Maven compiles the game and its test, then runs it: `Tests run: 1, Failures: 0`. On a machine without a screen or
without OpenGL 3.3 (some build servers), the test is skipped instead, with the reason.

The engine only writes its warnings and errors during the tests, so a failure stays easy to find. To read everything,
run `mvn test -Dmightylib.logs.level=info` (or `debug`), or call
[[api:EngineConfig#setLogLevel(ELogLevel)|setLogLevel]] in the settings of the test: a level set by your game is kept
in its tests too.

## Check that a frame allocates nothing

The code run at each tick or frame (an update, a draw) should not allocate objects: the garbage collector then has
nothing to collect, and never pauses the game to do it. [[api:Allocations]], from the same kit, checks it in a test.
Here the sparks of a game keep their positions in arrays allocated once, and the test checks that an update allocates
nothing:

[[example:SparksTest#allocations]]

`assertNoAllocationPerOperation` runs your operations N times, then 4N times, over a few passes, and fails when they
allocate 1 byte or more each. Comparing N with 4N cancels what the JVM allocates whatever you measure (code not
compiled yet, the measure itself), so you never guess a fixed number of bytes. Only the thread that calls it is
measured: the operations run on it. A real allocation costs at least 16 bytes, so the threshold of 1 byte is the
same for any operation.

## Run the tests in parallel

Once your game has many tests, run them in parallel: JUnit runs several test classes at once, on several threads.
Turn it on in the `pom.xml` of your game, in the configuration of Surefire (the Maven plugin that runs the tests):

```xml
<build>
    <plugins>
        <plugin>
            <groupId>org.apache.maven.plugins</groupId>
            <artifactId>maven-surefire-plugin</artifactId>
            <configuration>
                <properties>
                    <configurationParameters>
                        junit.jupiter.execution.parallel.enabled = ${mightylib.test.parallel}
                        junit.jupiter.execution.parallel.mode.default = same_thread
                        junit.jupiter.execution.parallel.mode.classes.default = concurrent
                    </configurationParameters>
                </properties>
            </configuration>
        </plugin>
    </plugins>
</build>
```

The classes run at once, the methods of a class one after the other. What runs in parallel depends on the
annotation:

- the classes with [[api:MightyEngineTest]] (an engine without window per test) run at once, each engine on the
  thread of its test; a class may even run its methods at once with `@Execution(ExecutionMode.CONCURRENT)`;
- the classes with [[api:MightySceneTest]] run one after the other, on one thread, alongside the others: a window
  and its events live on one thread (the thread of GLFW, the library behind the windows), so all the scene tests
  share it. Leave these classes at the top level, without `@Execution(ExecutionMode.CONCURRENT)`: the kit refuses
  it, with the reason.

`mightylib.test.parallel`, a property of the parent pom, is `true`, and `false` on macOS: there the windows must be
created on the first thread of the process, which runs the tests only when they run in series.

A message logged outside any engine (a thread of your own, a static initializer) reaches every engine running at
that moment: an error there fails every test running then. A test class that checks something shared by the whole
process (it replaces `System.out`, sets a system property, logs an error outside any engine on purpose) runs alone
with `@Isolated` (from JUnit).

To go further, Surefire can also start several JVMs (`forkCount`), each running a part of the classes: it adds to
the parallel execution inside each JVM.

## Test without a window

A test of your scripts or of a level needs no window: `MightyTest.headless(config).start()` gives a
[[api:TestEngine]] without window nor OpenGL, quicker to start and run. Its inputs belong to the engine and no device
reaches them: [[api:TestEngine#press(InputAction,int)|press(action, ticks)]], `hold`, `release` and `releaseInputs`
simulate the actions of your game, read by your code and by the module `input` of the scripts. The animations the
scripts declare run as with a window (frames, events, the end of a clip, points and boxes) and are just not drawn; a
sound plays silently and `camera.shake` does nothing.

[[example:LuaLeversTest#headless]]

An action pressed holds for its whole tick: update your world once per tick, as the game does, or the script sees it
again at each update. The keys, the mouse and the text are not simulated without a window: test them with
[[api:MightySceneTest]].

## Several engines in one test

A test may start several engines, a server and its client for example. The kit gives each call its engine: a call
of `server` (a `step`, a command, a scene) runs with the server as the engine of the thread, the time of the server,
its window. Between two calls, the code of your test runs under the last engine started, until it is closed. To run
code of the test under another engine, give it to `run` or `supply`:

[[example:TwoEnginesTest#two-engines]]

An engine is driven from the thread that started it: start each one in the test that uses it.

Next: [use the debug console](debug-console.md).
