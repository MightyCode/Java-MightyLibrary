# Random draws

A chest holds a random treasure, sparks fly at random, a step sounds a little different each time. You want surprise
for the player, and none for yourself: a test must find the same chests at each run, a bug seen once must be seen
again. The engine draws everything from one *seed*: the same seed gives the same draws.

## Draw in a stream

[[api:Engine#random()|engine.random()]] gives several independent generators, the *streams*. Each one is a
[[api:SeededRandom]]:

| Stream | For |
|---|---|
| [[api:RandomStreams#game()|game()]] | what counts: the rules, the enemies, the places |
| [[api:RandomStreams#effects()|effects()]] | what is only seen; the particles and the shakes of the camera draw here |
| [[api:RandomStreams#sounds()|sounds()]] | what is only heard; the variants of the [sounds](sounds.md) are drawn here |
| [[api:RandomStreams#stream|stream(name)]] | a part of your game that must not depend on the others |

Why several? With a single one, one more spark would change the next treasure. A stream depends on the seed and on its
own name only: add a stream to your game, or draw more in one, and the others stay the same.

[[example:RandomLoot#stream]]

A `SeededRandom` is a `java.util.Random`: it goes wherever one is asked, `Collections.shuffle` for example. It adds what
a game needs:

[[example:RandomLoot#draw]]

- [[api:SeededRandom#range(int,int)|range(min, max)]] includes both bounds with integers; with `float` numbers, `max` is
  excluded.
- [[api:SeededRandom#chance|chance(probability)]] is true that often.
- [[api:SeededRandom#pick|pick(list)]] gives an element of the list.

These draws can be predicted from the seed: never use them for a password or a token.

## Choose the seed

Without a choice, the engine draws a seed at each start and writes it in the log: `Random seed : 1804289383 (drawn at the
start)`. To replay a run:

- `-Dmightylib.random.seed=1804289383` when launching, without changing the code;
- [[api:EngineConfig#setRandomSeed]] in the configuration (the option above wins);
- the command `random seed 1804289383` in the console. `random` alone shows the seed and each stream.

[[api:RandomStreams#setSeed|setSeed]] puts every stream at the start of its draws, when a run or a level starts:

[[example:RandomLoot#seed]]

The generators stay the same objects: those you keep in a field follow the new seed.

The seed gives the same draws, not the same run: the keys and the duration of the ticks differ. To see the whole run
again, use a [replay](replays.md).

## Save in the middle of a run

The seed alone would start the draws again: the player would load a save to open the same chest twice. Save also the
[[api:SeededRandom#state()|state()]] of the streams, one number each, and give it back with
[[api:SeededRandom#setState|setState]]:

[[example:RandomLoot#save]]

## Test

The [test kit](../getting-started/test-your-game.md) starts each engine with the same seed,
[[api:TestEngine#RANDOM_SEED]], unless your configuration gives one. The scene tests, which share an engine, get it back
before each test; [[api:TestEngine#resetRandom()|resetRandom()]] does it in the middle of one.

[[example:RandomLootTest#test]]

## Draw in a worker

A stream is read on the main thread only: two threads would take its draws in an order that changes at each run. Give a
task its own generator, made on the main thread with [[api:SeededRandom#fork()|fork()]]:

[[example:RandomLoot#worker]]

## In a script

`math.random` draws in the stream of the game, with the arguments of Lua: `math.random()`, `math.random(6)`,
`math.random(5, 20)`. `math.randomseed` is refused: a script would change the draws of the whole game.

For the rest, the module `random` takes the same arguments: `random.effects()` for what is only seen or heard,
`random.stream("mygame:loot", 5, 20)` for a stream of your game, the same one as in Java.

## What is guaranteed

- The same seed and the same calls give the same draws, on every machine and every version of Java. This covers the
  methods [[api:SeededRandom]] declares, not `ints()` nor the methods later versions of Java add to `Random`.
- A whole game is the same only if its ticks have the same duration and its inputs come at the same ticks. The test kit
  does that. A real game does not: the duration of its ticks varies, so the seed gives the same draws, maybe not at the
  same moments.
- Some draws are asked by you: [[api:Tweening#initRandomTweening]] and [[api:WaveFunctionCollapseGrid]] take a
  generator, because only you know whether they count for the game.

## See also

- [From the menu to the result](menu-to-result.md): "Same wind again", a seed drawn for the next game.
- [Particles](particles.md) and [Follow camera](follow-camera.md): what draws in `effects()`, and how to give them
  another generator.
- [The time of the game](game-time.md): the duration of a tick.
- [Entity scripts](entity-scripts.md): the modules a script reads.
