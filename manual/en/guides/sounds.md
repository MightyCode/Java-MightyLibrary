# Sounds

Play the sounds of your game: a click everywhere, a fire heard from where it burns, a river along its bank, steps that
never sound alike. The engine follows as many sounds as your world has, and gives the voices of the sound card to the
ones that matter most where the player stands.

The music has its own guide: [Music](music.md). The sounds of the objects of a map and of Lua scripts are in
[Tiled maps](tiled-maps.md#sounds-in-the-map) and [Entity scripts](entity-scripts.md#the-sounds-of-an-entity); what
follows applies to them too.

## Play a sound

Put the files in the folder `sounds` of your resources (Ogg, WAV, MP3, FLAC), and register the loader of the sounds:

[[example:HarborSounds#config]]

A sound is played by the name of its file, without its extension:

[[example:HarborSounds#play]]

A sound whose file is not loaded yet waits in silence, then starts at its beginning. List your sounds in the batches of
your scene, so they are ready when it starts.

[[api:ISoundService#play(SoundSettings)|play]] takes [[api:SoundSettings]] and gives an [[api:ISound]], that you keep
to change it:

| Setting | Effect |
|---|---|
| `volume`, `pitch` | as recorded by default; a pitch of 2 is twice as fast and one octave higher |
| `loop()` | plays until you stop it |
| `delay(seconds)`, `startAt(seconds)` | starts later, or further in the file |
| `node(name)` | the node of the volumes it belongs to, [below](#volumes) |
| `position`, `follow`, `size`, `range`… | its place, [below](#place-a-sound) |
| `pan` | its side, without a place, [below](#left-or-right-without-a-place) |
| `priority` | who keeps a voice when there are too many sounds, [below](#more-sounds-than-voices) |
| `acrossScenes()` | goes on in the next scene, instead of stopping with its own |

[[api:ISound#stop(float)|stop(seconds)]] fades the sound out: a loop that stops at once clicks.

**Short sounds**, played often and never changed, need no object:
[[api:ISoundService#playOnce(SoundData,float,float)|playOnce]] plays the sound and forgets it, without allocating
anything.

[[example:HarborSounds#once]]

## Volumes

Each sound belongs to a node of the *gain tree*, a file of your project given to
`EngineConfig.setGainTreePath`. The volume heard is the one of the sound, times its node, times every node above it:

[[example:harbor.gaintree]]

A sound that names no node goes under `sfx` when your tree has it, under its root else.

### The volumes of the player

A node has two values that multiply each other: the *gain*, which is your mix and what your game does with it, and the
*volume*, which is the slider of the player. Neither overwrites the other:

[[example:HarborSounds#volumes]]

Come back from the dive, and the ambience is as quiet as the player asked. With a duration,
[[api:ISoundService#changeGain(String,float,float)|changeGain]] fades from the gain the node has now, so two
changes close together do not jump.

[[api:SoundOptions#volume|SoundOptions.volume]] declares an [option](player-options.md), and
[[api:SoundOptions#nodeVolume|nodeVolume]] is its effect: register both, and the engine keeps the value and applies it
at the next run. The slider goes from 0 to 1 and what is heard is its square, so that its middle sounds like the
middle. A node your tree does not have is an error in the log when the game starts: give your tests the same tree.

The volume of everything, the silence when the player goes to another program, and the strength of the left and the
right are already [options of the engine](player-options.md#the-options-of-the-engine).

A node can also pause with the time of the game, while the menu goes on: see
[The time of the game](game-time.md#sounds-that-pause-with-the-game).

## Place a sound

Give a sound a position, and it is heard from there: weaker with the distance, on its side of the headphones. The
units are the ones of your world.

[[example:HarborSounds#place]]

- [[api:SoundSettings#range(float)|range]] is the distance from which it is no longer heard: the width of the view by
  default. [[api:SoundSettings#fullVolumeRadius(float)|fullVolumeRadius]] is the distance up to which it keeps its
  whole volume.
- [[api:SoundSettings#size(float,float)|size]] makes a box of it, centered on its position: one sound for a whole river.
  Inside, it is heard whole and in the center; outside, from its nearest side.
- [[api:SoundSettings#follow(ITarget2D)|follow]] ties the sound to something that moves.
- Record placed sounds in mono: a stereo file is mixed into one point.

**Who hears.** By default, the center of the camera of the scene. In a game with a character, let the character hear
([[api:ISoundListener#follow(ITarget2D)|follow]]): when the camera looks ahead or shakes, the sounds stay where they
are. Each scene has its own listener. Left and right are those of the screen: when the camera turns, the sounds turn with
what the player sees.

**How it falls.** The volume goes down in a straight line from the full volume radius to the range
([[api:ISoundFalloff#LINEAR|LINEAR]]). [[api:ISoundFalloff#QUADRATIC|QUADRATIC]] falls fast near the sound. Your own
curve is a function, from 0 (at the full volume radius) to 1 (at the range):

[[example:HarborSounds#falloff]]

It is called for each placed sound at each tick: compute, do not allocate.

### Left or right, without a place

When the screen does not move, you often know the side yourself: the player on the left, the player on the right. Give
it with [[api:SoundSettings#pan(float)|pan]], from -1 (left) to 1 (right). The sound keeps its volume, and no listener
counts:

[[example:HarborSounds#pan]]

A sound has a place or a side, never both: the last one you give replaces the other. `playOnce` takes a side too, after
the volume and the pitch, and [[api:ISound#setPan(float)|setPan]] moves a sound that plays.

How far to the side is an option of the player, [[api:EngineOptionKeys#PAN_STRENGTH|PAN_STRENGTH]]: 0 puts every placed
sound in the middle. It is 0.8 by default, so a sound at -1 is still heard a little on the right.

For someone who hears with one ear, or plays on one speaker, the option [[api:EngineOptionKeys#MONO|MONO]] makes
everything the same on both sides: the two sides of a stereo music are mixed too, and nothing is lost.
[[api:ISound#pan()|pan()]] still gives the side of a sound, for a caption that shows it.

## More sounds than voices

A game plays 32 sounds at once at most (`EngineConfig.setSoundVoices`): a player tells no more apart. Launch as many as
your world has. At each tick, the voices go to the highest [[api:ESoundPriority|priority]], then to the loudest where
the player is. For the others:

- **A loop** becomes *virtual*: silent, its time goes on, and it comes back at the right place when a voice is free or
  when the player comes near. A sound that is not a loop does the same with `resumable(true)`: a line of dialogue.
- **A short sound** is dropped: a step heard late is worse than no step.

A sound out of range takes no voice. A map can therefore have hundreds of fires, all launched when it starts, without
any code that starts and stops them around the player. Keep them under a thousand: beyond, the engine warns you, since
it is often a loop launched again and again.

`ESoundPriority.ALWAYS` never gives its voice up: keep it for the few sounds that the player must hear.

## Sounds that never sound alike

The same step played ten times sounds like a machine. A *description*, a file `.sound` beside your audio files, lists
several recordings and what is drawn at each launch:

[[example:step.sound]]

You play its name, `step`, as any sound: the code does not change when a sound gets variants. The draws come from a stream of their own ([Random draws](random.md)): a sound never changes the
game.

| Field | Effect |
|---|---|
| `variants` | the sounds to draw from, required; `{"name", "weight", "volume", "pitch"}` to set one of them |
| `order` | which variant comes next: `random`, `sequence` or `shuffle`, see below |
| `volume`, `pitch` | a number, or `[min, max]` drawn at each launch; they multiply the ones of the launch |
| `node`, `priority`, `range`, `fullVolumeRadius`, `panWidth` | what a launch that does not give them takes |
| `falloff` | the same, `linear` or `quadratic` |
| `maxVoices` | how many of this sound are heard at once: twenty coins picked up together are not twenty times louder |
| `minInterval` | the seconds between two launches: a sound launched sooner is not played, unless it loops |

The [[api:ESoundOrder|order]] is shared by everything that plays this name:

- `random`, the default one, draws by the weights, and never the same variant twice in a row.
- `shuffle` plays every variant once before any comes back: with a few recordings, none seems to be missing or to come
  too often.
- `sequence` follows the list, then starts again: the tick and the tock of a clock. The weights do not count.

A file only fills an object that your code can build, where `falloff` also takes a curve of yours:

[[example:HarborSounds#description]]

## Long sounds

A file of ten seconds or more stays compressed in memory and is decoded while it plays, when it is an Ogg: three
megabytes for a music instead of thirty. Nothing changes in the way you play it. Encode your long sounds in Ogg, the
other formats are always decoded whole; `EngineConfig.setSoundStreamSeconds` changes the duration.

## When the scene changes

A sound belongs to the scene that launches it, and stops with it. Launched with
[[api:SoundSettings#acrossScenes()|acrossScenes()]], it goes on: the door that closes behind the player.

## Listen to every sound

Captions for players who do not hear, a radar of noises, a log for your tests: put an object of yours around the sound
service. [[api:ServicesSection#wrap|wrap]] gives it the service that the engine made, and everything that plays a sound
goes through it, scripts, maps and entities included:

[[example:CaptionedSounds#plugin]]

[[api:ForwardingSoundService]] passes every call on: override the ones that matter to you. The short forms (`play(name)`,
`playOnce(sound)`) go through the full ones, so four methods see every sound. The music is a group of sounds launched
by `playTogether`.

[[example:CaptionedSounds#wrapper]]

The list is a service of its own, that the scene reads with `engine().service(Captions.KEY)`. Do not cast
`engine().sound()` to your class: another plugin may put something around it.

[[example:CaptionedSounds#captions]]

To caption only what is heard, keep the [[api:ISound]] that `play` returns, and read
[[api:ISound#distanceVolume()|distanceVolume()]] and [[api:ISound#pan()|pan()]] after the next tick: its strength and
its side.

`wrap` works for every service of the engine, whatever makes it: the service of the engine, the silent one of a machine
without sound card, the one of the test kit.

## Add a file format

A [[api:SoundDecoder]] turns a file into samples. This one reads a melody written as text:

[[example:noon.notes]]

[[example:NotesDecoder#decoder]]

Give it to the loader of the sounds; `play("noon")` then plays `sounds/noon.notes`:

[[example:NotesDecoder#plugin]]

It runs on a worker thread. A decoder that also gives a [[api:ISoundStreamSource]] (`stream`) has its long files decoded
while they play.

## Write your own output

The rules (voices, priorities, distances, volumes) are in the [[api:SoundService]]; what plays is an
[[api:ISoundDevice]], that receives a volume and a side already computed for each voice. Write your own for another
sound library, or go around the one of the engine:

[[example:MeteredSound#meter]]

The other calls go to the device as they are. The service is replaced by the same one with your device, and a silent one
where there is no sound card:

[[example:MeteredSound#plugin]]

The second argument is the content of the gain tree, `null` for none:
`FileMethods.readJSONObject(engine.resources().sources(), path)` reads yours.

## See what plays

| Command | Effect |
|---|---|
| `sounds` | every sound: its state, its voice, its distance, its volume; the voices used and the CPU time of a tick |
| `sounds gains` | the gain tree, each node with its gain, the volume of the player and what is heard |
| `sounds draw on` | draws the listener, the sounds and their ranges in a scene that calls [[api:ISoundService#debugDraw]] |
| `stats sound` | the CPU time of a tick and the number of sounds, for a game that measures itself |

Start the game with `-Dmightylib.sound=silent` to run without sound: the sounds last as long as if they were heard, so
your game behaves the same.

## See also

- [Options of the player](player-options.md): the volumes kept from a run to the next, their screen.
- [Music](music.md): one music at a time, in layers, from a scene to the next.
- [Tiled maps](tiled-maps.md#sounds-in-the-map): a sound that is only an object of the map.
- [Entity scripts](entity-scripts.md#the-sounds-of-an-entity): the sounds of a Lua script.
- [The time of the game](game-time.md#sounds-that-pause-with-the-game): what pauses with the game.
- [Demo scenes](../reference/demo-scenes.md): `Sound2D` and `SoundMap2D`, hundreds of sounds in a map.
