# Animations

A character walks, swings a sword, takes a hit: each of these is a *clip*, a row of frames cut from one sheet. The
engine reads the clips of a character from a file (the export of Aseprite, or its own JSON format), plays them in
every direction, tells your code when a frame says something happens ("step", "hit"), and gives the points and boxes
drawn on the frames (the hand, the blade of the sword) where the character stands in the world. A small state machine
chooses which clip plays.

## A minimal example

The knight of this page is drawn in Aseprite and exported with its sheet. Its clips play through an
[[api:Animator]]; a listener hears the events of their frames:

[[example:KnightAnimations#listener]]

A state machine chooses the clip from the state of your game: walk while an arrow is held, attack on a key, back to
idle at the end of the attack.

[[example:KnightAnimations#machine]]

At each tick the machine chooses first, then the animator advances: a clip entered in this tick sends the events of
its first frame in the same tick.

[[example:KnightAnimations#tick]]

## The set of a character

An [[api:AnimationSetData]] is a resource: one texture and its named clips ([[api:AnimationClip]]). Each frame has a
rectangle in the sheet, a duration in seconds and an *origin*, the pixel of the frame placed at the position of the
renderer (the feet of the character, usually). A frame also carries named *points* and *boxes* in pixels from its
origin, and *events*. The file is read by the reader of its extension, so a game can add its own format.

Load a set like any other resource, by its name (the file name without its extension):
`resources().getResource(AnimationSetData.class, "knight")`. While it loads, the animator plays a fallback clip
and its renderer draws nothing, so a scene never waits for it; a batch that lists the set holds its texture too. A
set changed on disk is reloaded in place: a clip that keeps its name keeps its frame.

### Export from Aseprite

!!! note "Experimental"
    The reader of Aseprite (package `resources.animation.aseprite`) is experimental: its API may still change.

Draw in Aseprite, then export the sheet and its data from the command line, in the folder `animations/` of your
resources:

```
aseprite -b knight.aseprite --sheet ../textures/knight.png --data knight.aseprite.json --format json-array --list-tags --list-slices --list-layers
```

Aseprite writes in `meta.image` the name of the sheet alone, without its folder. The engine looks for this image beside
the JSON file, then for the texture of your resources (declared in `textures.json`) that has this name without its
extension: here `knight`. A `meta.image` written by hand with a folder leads from the JSON file to the image. In
Aseprite:

- each **tag** is a clip, with its direction (forward, reverse, ping-pong) and its repeat count (no repeat: it loops).
  As in Aseprite, the repeat of a ping-pong tag counts each way: 2 plays there and back, 1 only there;
- the slice named **`origin`** gives the origin of the frames: its pivot, else the middle of the bottom of its box;
- any other **slice** is a point (it has a pivot, or no size) or a box, by its name: `hand`, `hurt`, `hit`. A key of a
  slice is valid from its frame to the next key, as in Aseprite;
- the **user data of the cels** of the layer named **`events`** are the events of their frame, separated by commas.

The JSON export is read, not the `.aseprite` file: the format of the export is documented and stable, and the game
does not need Aseprite to run.

### The format of the engine

Without Aseprite, write a `.anim` file by hand:

```json
{
  "texture": "knight",
  "origin": [8, 16],
  "clips": {
    "idle": {
      "frames": [
        { "rect": [0, 0, 16, 16], "duration": 0.4 },
        { "rect": [16, 0, 16, 16], "duration": 0.4 }
      ]
    },
    "attack": {
      "direction": "forward",
      "repeat": 1,
      "frames": [
        { "rect": [96, 0, 16, 16], "duration": 0.12, "points": { "hand": [-4, -10] } },
        { "rect": [112, 0, 16, 16], "duration": 0.06, "events": ["swing"] },
        { "rect": [128, 0, 16, 16], "duration": 0.14, "boxes": { "hit": [3, -10, 5, 6] }, "events": ["hit"] }
      ]
    }
  }
}
```

`texture` is a name of texture, or the path of an image relative to the file. Points `[x, y]` and boxes
`[x, y, width, height]` are in pixels from the origin, y downwards. `direction` is `forward`, `reverse`, `pingpong` or
`pingpong_reverse`; `repeat` 0 or absent loops. An error names the file and the place (`clips.attack.frames[2].duration`).

### A tile set of Tiled

A tile set of Tiled (`.tsj`) is also a set of animations of its name, once [[api:Tiled#register|Tiled.register]]
registered its readers: a clip per tile, so that an object placed as a tile is drawn by its tile
([Entity scripts](entity-scripts.md#an-entity-drawn-by-its-tile)). A tile animated in Tiled gives its frames, each a
tile, their durations in milliseconds read as seconds; a still tile gives a clip of itself alone. The origin of the
frames is their top-left corner: the tile covers the box of its object.

Three properties of a tile, set in Tiled, tell how its clip plays:

| Property | Type | What it sets |
|---|---|---|
| `clip` | string | the name of the clip; `tile<id>` without it, or when another tile has that name (a warning) |
| `repeat` | int | the turns before the clip ends, 0 (default) loops |
| `direction` | string | `forward` (default), `backward` or `pingpong` |

A tile set gives neither points, boxes nor events: write a `.anim` or export from Aseprite for those.
[[api:TileSetAnimations]] makes the same clips from any [[api:TileSet]], whatever its format.

## Play

[[api:Animator#play(String)|play]] starts a clip by its name; the clip already playing goes on unless you ask to
restart it. [[api:Animator#playFor|playFor]] plays a clip in a given time (an attack that lasts what the game says).
[[api:Animator#show|show]] poses a clip at a frame (its last one by default) without its events nor its end: a door
found open when the player comes back is shown open, it does not play its opening again.
On the current [[api:Animation]]: [[api:Animation#setAnimationSpeed|setAnimationSpeed]] (negative: backwards from
the current frame, a lever pulled back; a clip that does not loop ends at the start of its first frame),
[[api:Animation#setProgress(float)|setProgress]] (from 0 to 1, a charge bar that drives the frame) and
[[api:Animation#progress|progress]], [[api:Animation#isAnimationFinished|isAnimationFinished]] for a clip that does not
loop.

The events of every frame crossed are sent, even when a long tick crosses several frames, then
`onAnimationEnd` when a clip that does not loop ends. They are sent during `update`, on the thread of the game: the
listener can change the clip at once.

## Tint

[[api:Animation2DRenderer#setTint|setTint]] multiplies the frames by a color: green when poisoned, dark when
frozen. White draws them unchanged. The tint is the vertex color of the batched draw, so characters of different tints
are still drawn together. A product only darkens: for a white flash, use a flash.

## Flash

[[api:Animation2DRenderer#setFlash|setFlash]] mixes the frames towards a color, from 0 (unchanged) to 1 (the color
alone): the dark parts turn white too, and the transparent parts stay transparent. The flash comes after the tint and
before the light, so a character hit in the dark stays in the dark. Like the tint, it does not break the batch. A
textured [[api:RectangleRenderer]] has it too, and your own renderer can implement [[api:IFlashable]].

A flash lasts. In an entity world, a [[api:FlashComponent]] holds it over time and gives it to every sprite,
animation and [pattern of tiles](entity-scripts.md#an-entity-filled-with-tiles) of its entity:

[[example:KnightAnimations#flash]]

[[api:FlashComponent#play|play]] shows the color during a time, [[api:FlashComponent#blink(Color4f,float,float)|blink]]
during the first half of each period, for a time or until [[api:FlashComponent#stop|stop]]. A new flash replaces the
one going on. In Lua, an entity declares `flash = {}` in its components, then calls
`self.flash:play("#ffffff", 0.1)`.

Without entities, hold a [[api:SpriteFlash]]: update it at each tick, then give it to your renderer with
[[api:SpriteFlash#applyTo|applyTo]]. Its [[api:SpriteFlash#setCurve|setCurve]] makes the flash fade instead of ending
at once, and [[api:SpriteFlash#amount|amount]] lets you drive something else with it, such as the color of a text.

## Shake

A hit shakes too. In an entity world, a [[api:ShakeComponent]] draws the sprites and the animations of its entity at
their place plus an offset drawn at random at each tick, as the hero above when it is hurt.
[[api:ShakeComponent#shake(float,float,float)|shake(seconds, x, y)]] goes from these amplitudes, in units, down to 0;
for another curve, give it a [[api:Shaking2D]]. Only the drawing moves: the entity, its body, its boxes and the points
of its animation stay where they are, so a shake never changes a collision. What you draw yourself with the entity
reads [[api:ShakeComponent#offset|offset]]. In Lua, an entity declares `shake = {}` in its components, then calls
`self.shake:play(0.3, 0.125)`.

## The state machine

[[api:AnimationStateMachine]] keeps the rules out of your update: each state plays a clip (by default the clip of its
name), its transitions are conditions checked in their order, and [[api:AnimationStateMachine#any|any]] adds a
transition from every state, by priority, checked first. One change at most per `update`. A state can set a speed, a
time to play its clip in ([[api:AnimationStateMachine.State#playFor|playFor]]), and run code on enter and exit.
[[api:AnimationStateMachine#force|force]] enters a state at once (a hit taken).

The rules are written in Java, by predicates: the conditions are your own fields, so there is no table of parameters
to keep in step with the game.

## Points and boxes in the world

[[api:Animation2DRenderer#point(String,Vector2f)|point]] and [[api:Animation2DRenderer#box(String,Vector4f)|box]]
give a point or a box of the current frame in units of the world, where the renderer draws it: scaled, flipped, at the
pixels per unit of its texture. They return false when the frame has none: the box `hit` exists only in the frames
where the sword hits.

## With entities

!!! note "Experimental"
    The package `entities` is experimental: its API may still change.

An [[api:AnimationComponent]] draws an animation at the place of its [[api:Entity]], updates its state machine
([[api:AnimationComponent#setStateMachine|setStateMachine]]) and its animator by the time of the world, and gives the
events to the components of the entity then to the entity: the hooks `onAnimationEvent` and `onAnimationEnd` (one that
throws removes the entity), and a signal to the entity itself when
[[api:AnimationComponent#setSignalEvents|setSignalEvents]] is on. Its `point` and `box` place the renderer at the
entity first. [[api:AnimationComponent#setRemoveEntityWhenFinished|setRemoveEntityWhenFinished]] removes the entity
at the end of its clip: a puff of smoke or a spark that plays once.

[[example:KnightAnimations#entity]]

This one gives the component a renderer: it needs a window. For entities that also run without one, in a server or in
a quick test, [[api:AnimationComponent#of|AnimationComponent.of(animator)]] makes the choice: drawn in an engine with
windows (call it in the code of a launched scene), without drawing otherwise, with the same frames, events and ends.

For a clip that plays once, the world makes the entity for you:
[[api:EntityWorld#effect(AnimationSetData,String,float,float)|effect]]
plays a clip that ends at a point of the world, the origin of its frames at that point, then removes the entity and
frees its drawing. It returns the entity, and an [[api:EffectOptions]] changes what the effect looks like and where it
goes:

[[example:OneShotEffects#effect]]

The [[api:EffectOptions#frame|frame]] of the options is the one that carries the
[marks left by particles](particles.md): moved by a [[api:Scroll2D]] ([[api:Scroll2D#drive|drive]]), it takes the
explosions along with the ground, whatever its speed at each tick. `velocity` is for an effect that keeps its own speed.

`createdBy(entity)` puts the effect in the group of an entity, at its layer and depth: it leaves with the room. An
effect plays to its end out of the [active area](entities.md) too. For the point where a shell lands, take the contact
of the hit in `onHitLanded` ([[api:Hit#contactX]], [[api:Hit#contactY]]); for several bursts one after the other, ask
them to a [scheduler](scheduling.md#call-something-later). A clip that loops, a clip the set does not have or a
set that is not loaded is refused with an `IllegalArgumentException`.

## Debug

The command `anim` lists the sets and their clips (`anim sets`), tells what an entity plays (`anim entity knight`:
clip, frame, progress, state, its points and boxes in the world), and draws the points (crosses) and boxes of the
entities (`anim draw on`, a color per name; the scene calls `EntityWorld.debugDraw`). The events sent are written in
the log at the level DEBUG.

## See also

- [Entities](entities.md): the world, the hooks and the signals of the entities.
- [Particles](particles.md): sparks, smoke and debris by the hundreds, where a one-shot effect plays one clip.
- [Units of the world](world-units.md): the pixels per unit of a texture, used by the points and boxes.
- [Tiled maps](tiled-maps.md): draw a character between the layers of a room.
