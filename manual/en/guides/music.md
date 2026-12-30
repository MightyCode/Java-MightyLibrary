# Music

One music plays at a time, from a scene to the next, until your game asks for another one. A music can have several
layers that play together: a calm one everywhere, the drums when an enemy comes. The game changes how loud each layer
is, the music never starts again.

## Play a music

A music is a file `.music` beside the sounds, that names its layers:

[[example:harbor.music]]

Its layers are sounds, so it needs both loaders:

[[example:HarborMusic#config]]

Ask for it by its name:

[[example:HarborMusic#play]]

[[api:IMusicService#play(String)|play]] does nothing when this music already plays: every scene of an area asks for its
music when it starts, and the player hears no cut between them. Another name replaces the current one in a fade. When
its files are not loaded yet, the former music goes on until they are.

A plain audio file is a music too: `play("theme")` plays `sounds/theme.ogg` with a single layer, without any file
`.music`.

| Call | Effect |
|---|---|
| `play(name)`, `play(name, seconds)` | replaces the music, in its own fade or in this one (0: at once) |
| `play(name, mix)` | starts with this mix; only changes the mix when this music already plays |
| `mix(name)`, `mix(name, seconds)` | brings each layer to its volume in this mix |
| `setLayerVolume(layer, volume, seconds)` | one layer alone, until the next mix |
| `pause()`, `resume()` | keeps its position |
| `stop()`, `stop(seconds)` | in its own fade, or in this one |
| `current()`, `currentMix()`, `position()` | what was asked for last, and where it is |

## Layers and mixes

The layers start together and stay together to the sample, even the silent ones: the drums always come in on the beat.
For that, record them as one music:

- the same length and the same sample rate: the first layer gives the length, and a music whose layers differ in sample
  rate does not play;
- in Ogg, since a music lasts: its layers are decoded while they play.

| Field | Effect |
|---|---|
| `layers` | the layers, in order: `name`, and `sound`, the name of its audio file |
| `mixes` | for each mix, the volume of its layers; a layer that is not named is silent |
| `mix` | the first mix, required when there are mixes; without mixes, every layer is heard |
| `volume`, `node` | the volume of the whole, and its node of the [gain tree](sounds.md#volumes): `music` when your tree has it |
| `loop` | `true` by default |
| `fade`, `mixFade` | the seconds of the fade with another music (1) and between two mixes (0.5) |
| `bpm`, `firstBeat` | the beats per minute, and the second of the first beat |

Each layer takes one of the [voices](sounds.md#more-sounds-than-voices) of the engine while the music plays, two musics'
worth during a fade.

## An introduction, then a loop

An Ogg file can say where its loop starts: the introduction is heard once, then the music goes round without a seam. Add
the tags `LOOPSTART` and `LOOPLENGTH` (or `LOOPEND`), in samples, with your audio editor. They work for any looping
sound; in a music, those of the first layer count.

## On the beat

With `bpm`, [[api:IMusicService#beat()|beat()]] tells where the music is, in beats: 12.25 is a quarter of a beat after
the thirteenth. It follows what is heard, whatever the frames per second:

[[example:HarborMusic#beat]]

It is `NaN` before the music starts and for a music without `bpm`.

## A music made by your code

A file `.music` only fills a [[api:Music]], that your code can build. Its layers can also be computed while they play,
without any file:

[[example:GeneratedMusic#music]]

[[example:GeneratedMusic#source]]

The samples are asked for ahead of time, on another thread: what your code changes is heard up to a second later. Change
the mix for what must be heard at once.

## With the pause and the scenes

- The music goes on under the pause menu. To stop it with the time of the game, mark its node:
  `setNodeFollowsGameTime("music", true)` ([The time of the game](game-time.md#sounds-that-pause-with-the-game)).
  `setNodePitchFollowsGameTime("music", true)` slows it down with a slow motion, its layers still together.
  To follow a world paused or slowed down alone, give the clock of this world to
  [[api:IMusicService#setClock(IClock)|setClock]]; `setClock(null)` gives back the time of the game.
- A scene that must be silent calls `stop()`: leaving a scene stops its sounds, never the music.
- From Lua, the module `music` has `play`, `mix`, `stop`, `position` and `beat`. There, the fade of `play` comes before
  the mix: `music.play("harbor", 2, "tempest")`. See the [Lua API](../reference/lua-api.md).

## Replace the music service

A game with other rules (a playlist, a radio, a music library of its own) gives its [[api:IMusicService]]. This one plays
a record once, without layers:

[[example:JukeboxMusic#service]]

The other methods are as short: no mix, no beat. It takes the place of the one of the engine:

[[example:JukeboxMusic#plugin]]

`engine().music()`, the scripts and the command `music` then talk to it. To change one call and keep the rest, go
[around the service](sounds.md#listen-to-every-sound) with `wrap`: write a class that passes the other calls on.

## See what plays

| Command | Effect |
|---|---|
| `music` | the music, its mix, its beat, the volume of each layer |
| `music play cave 2`, `music mix combat`, `music stop` | tries a music or a mix while the game runs |

## See also

- [Sounds](sounds.md): the volumes, the voices, the sounds of the world.
- [The time of the game](game-time.md): what pauses with the game.
- [Demo scenes](../reference/demo-scenes.md): `Sound2D` (zone `music`), and `SoundMap2D` where the same music goes on.
