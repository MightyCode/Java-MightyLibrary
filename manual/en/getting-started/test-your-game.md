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
- `scene()` is the current scene, here your `CoinScene`.

The time of the game is driven by the test, not by the clock of the machine: each tick lasts the same, so the test
gives the same result on a fast machine and on a slow one. The test reads the position of the player through
`playerPosition()`, a method without `public`: the test is in the same package as the scene, so it can call it, and
the rest of your game cannot.

The kit also checks the engine for you: the test fails when the engine logs an error, or when the scene leaves an
OpenGL object behind once it ends (a leak).

## Run the tests

```bash
mvn test
```

Maven compiles the game and its test, then runs it: `Tests run: 1, Failures: 0`. On a machine without a screen or
without OpenGL 3.3 (some build servers), the test is skipped instead, with the reason.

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

Next: [use the debug console](debug-console.md).
