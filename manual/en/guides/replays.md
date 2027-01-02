# Replays

A tester says: "I jumped, and the door closed on me". You try ten times, it never happens. A bug depends on the exact
tick of each key, on the draws, on the duration of the frames of their machine: nobody can do that again by hand. The
engine can. It records the scene in progress, plays it again identically, and tells the first tick where something
differs.

## Replay the bug you have just seen

While you develop, nothing has to be started: every scene is recorded from its start, a few kilobytes per second in
memory. When you see the bug, open the [console](../getting-started/debug-console.md):

```text
replay save door
replay play door
```

The scene starts again and plays alone, with the same keys, the same draws, the same durations. The title of the window
shows where it is. Escape gives you the controls back, from there. At the end you have them too, and the console says
whether the run was identical.

- `replay play door until 1240` stops at this tick, with the clock of the game paused: look at the entities, draw the
  boxes, then `time step 1` to advance one tick at a time.
- `replay speed 4` or `replay speed max` goes faster, before or during a replay.
- `replay previous door` saves the scene before this one: you had already left it.

The files are in the folder `replays` of the folder of the player.

## Keep the run of a crash

When an exception stops the game while the scene is recorded, its run is written alone: `replays/crash-<date>.replay`.
Play it under your debugger: the same exception comes at the same tick. The ten latest are kept.

A game given to its players does not record: a replay holds everything typed in the game. For a version given to your
testers, tell them, and ask for it with [[api:EngineConfig#setReplayRecording]] or `-Dmightylib.replays=true`. Your game
can then write the run itself:

[[example:HailRun#save]]

A replay runs again the commands that were sent from outside the game: play only the files of people you trust.

## Write a scene that can be replayed

A replay does not record what the scene does: it gives the scene what it had received. So everything your rules read
must come from the engine:

| Yes | No |
|---|---|
| the [streams of draws](random.md): `engine.random().game()` | `Math.random()`, `new Random()` |
| the [time of the game](game-time.md): `deltaTime()` | `System.nanoTime()`, the date |
| the inputs of the scene | GLFW called directly |
| the save, the options, the [achievements](achievements.md), the files of the player | another file that changes between two runs, the network |

Beware also of a task of a worker: the tick where its result comes is not the same twice. Start it in the loading of the
scene, or make the rules wait for it for a fixed number of ticks.

[[example:HailRun#update]]

## Find what differs

After each tick, the replay compares the state with the recorded one: the entities, the bodies and the
zones of the arcade physics, the `game` stream and the named ones, the clock of the game, the camera. When they differ,
it goes on, and the report names the first tick and what differed there: `entities` alone, for example, tells that the
draws and the time were still the same.

What is only in the fields of your scene is unknown to the engine. Add it, in `init` or `launch`:

[[example:HailRun#check]]

A replay also survives most changes of your code, since it holds the inputs and not the results: fix the bug, play the
same file again, and look at what happens now. It then differs from the recorded run, as it must.

## Test

With the [test kit](../getting-started/test-your-game.md), check that a scene stays replayable, whatever is played
before:

[[example:HailRunTest#replayable]]

The scene given is made again for the replay. A scene registered by your plugin needs none: give `null`. The file of a
tester becomes a test too:

[[example:HailRunTest#file]]

## What a replay does to the player

Nothing. During a replay, the save, the options, the achievements and the files are those the scene had found. What it
writes or unlocks stays in memory and is forgotten at the next scene, where those of the player come back. The web pages
the scene opens ([[api:ILinkService]]) are not opened again.

## Limits

- One scene of the main window, from its start: a replay does not go through a change of scene, and the inputs of the
  other windows are not in it.
- The same version of the game and of its resources: another one is told before the first tick, and played anyway.
- The sounds are played but not compared.
- A file written from a worker by the scene of a replay may come after it, for real: ask for your writes on the main
  thread, as the saves and the options do.

## See also

- [Random draws](random.md) and [The time of the game](game-time.md): what your rules must read.
- [Test your game](../getting-started/test-your-game.md): the test kit.
