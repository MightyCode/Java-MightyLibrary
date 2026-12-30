# The time of the game

A game pauses under its menu, stops for a few frames when a blow lands, slows down for a dramatic jump. The menu, the
console and the debug camera must go on meanwhile. The engine gives each engine two clocks: the real time, which
nothing stops, and the time of the game, that you pause, slow down or freeze; the worlds of entities and of physics
follow the time of the game by themselves.

## Pause

Opening a pause menu over the scene is the work of a [screen](screens.md), which pauses the time of the game while it is
open. This page is about that time: what a pause stops, and how to pause it for something else.

The worlds need nothing: they follow the time of the game of their engine.

[[example:GameClock#worlds]]

The update of the scene pauses or resumes the game, and steps its worlds as always:

[[example:GameClock#update]]

[[api:GameTime#game()|GameTime.game()]] is the time of the game, a [[api:Clock]]:
[[api:Clock#pause()|pause()]] and [[api:Clock#resume()|resume()]] act from the next tick, so the tick of the key press
ends as it began. While it is paused:

- [[api:EntityWorld#update()|EntityWorld.update()]] calls nothing: no `update` of an entity, no callback of a script,
  no wait of `self:after` (its time stops too). The signals sent meanwhile wait for the next update. An entity is never
  called with a `dt` of 0.
- [[api:ArcadeWorld2D#step()|ArcadeWorld2D.step()]] runs no step.
- [[api:GameTime#DeltaTime()|GameTime.DeltaTime()]] is 0, so the tweenings and animations that read it stop.
- The [scheduler and the phases](scheduling.md) of a scene call nothing, a `Cooldown` waits.
- The rumble of the gamepads stops and resumes where it was.
- The [[api:FollowCamera2DComponent]] and its shake hold: they move by a fixed step at the pace of the game clock
  ([[api:FollowCamera2DComponent#setClock|setClock]] gives them the clock of a world, or the real one).

The scene itself is never paused: it holds the menu. What must move in the pause reads the real time:
[[api:GameTime#RealDeltaTime()|GameTime.RealDeltaTime()]] and [[api:GameTime#RealTime()|RealTime()]]. The text
menus, the scroll lists, the free camera and the console of the engine already do.

### Several pauses at once

A dialog stops the game, the player opens the pause menu over it, then closes the menu: the game must wait for the end
of the dialog. Give each reason to stop its own name, an [[api:Identifier]]:

[[example:GameClock#names]]

- The clock is paused while one name is left: [[api:Clock#resume(Identifier)|resume(name)]] lifts that pause only.
- Pausing twice under the same name is one pause: it can be asked at each tick.
- `pause()` and `resume()` without name are one more pause, enough for a game with a single menu.
- [[api:Clock#isPaused()|isPaused()]] says whether the clock is stopped, whoever asked it;
  [[api:Clock#isPausedBy(Identifier)|isPausedBy(name)]] whether this name holds it, and
  [[api:Clock#pauses()|pauses()]] lists the names, to find the one that was forgotten.
- Lift the pauses of a scene in its `unload()`: the clock belongs to the engine, the next scene would start stopped.

## Sounds that pause with the game

The music goes on under the pause menu; the footsteps and the machines of the level stop. Mark the nodes of the gain
tree whose sounds belong to the world:

[[example:GameClock#sounds]]

When the game pauses, every sound under that node (or under one of its children) pauses, those of the scripts and of
`playOnce` too, and goes on when it resumes; a sound still waiting for its delay starts after the pause. A sound the
game paused itself stays paused. A sound started during the pause plays: the menu decides. The nodes are described in
[Sounds](sounds.md#volumes).

In a slow motion, the same sounds may slow down too, lower and longer, those already playing included:

[[example:GameClock#pitch]]

The pitch the game gave to a sound stays and multiplies the speed of the time. The music and the sounds of a group
played together follow too when their node is under this one: put the music under another node to keep its pitch.

The sounds an entity carries ([[api:SoundComponent]], `self.sound`) follow the clock of their world by themselves, when
it has one of its own (below). For a sound the game starts,
[[api:SoundSettings#clock(IClock)|clock]] makes its pause and its pitch follow it instead of the time of the game, under
the same nodes. For the music, `engine.music().setClock(world.clock())`, and `setClock(null)` when that world is left: the
music goes from a scene to the next.

## Hit stop

A blow that lands stops the game for a few frames: the player feels it.

[[example:GameClock#hit]]

[[api:Clock#freeze(float)|freeze(seconds)]] counts in real seconds, whatever the scale. Two hits close together do not
add up: the freeze that ends the latest wins. A freeze is not a pause: the sounds and the rumble go on.

## Slow motion

[[example:GameClock#slow]]

[[api:Clock#setScale(float)|setScale]] multiplies the delta of the game: 0.5 is half speed, 2 double, 0 stopped. The
entities get the scaled `dt`. The physics cuts the time of its clock into steps of a fixed duration: at half speed it
steps one tick out of two, so the crates jump exactly as high as at normal speed, and they stay smooth: the engine
draws them between two steps (see below).

After a long tick (a hitch, a window dragged), the game moves 4 ticks at most, the real time stays exact:
`EngineConfig.setMaxGameDelta` changes that cap.

## Drawn between two ticks

The game moves at fixed ticks (60 per second by default), the screen often shows more frames (144 Hz). Each frame
draws what moves between its state before the last tick and its state now: the arcade bodies, the entities and the
follow camera are smooth whatever the frames per second and the speed of the game, one tick late (about 16 ms). Only
the drawing changes: collisions, scripts and tests read the positions of the tick.

- It is on by default: `EngineConfig.setInterpolation(false)` turns it off, and the tweak
  `mightylib:render.interpolation` (`tweak set mightylib:render.interpolation false`) while the game runs, to compare.
- A teleport is drawn at once: [[api:ArcadeBody#setPosition(float,float)|ArcadeBody.setPosition]], an entity added to
  a world and [[api:FollowCamera2DComponent#snapToTarget|snapToTarget]] start again from where they are; for the
  rest (a room built again), [[api:Entity#resetInterpolation()|Entity.resetInterpolation()]].
- A game that draws a body or an entity itself reads [[api:ArcadeBody#drawPosition(Vector2f)|drawPosition]] or
  [[api:Entity#drawPosition(Vector2f)|Entity.drawPosition]] instead of `x()` and `y()`.
- What the game moves itself, a renderer placed by hand or the value of a tweening, goes through a
  [[api:DrawnPoint2D]] or a [[api:DrawnValue]]: set at each tick, read at each frame. `jumpTo` is their teleport.

[[example:GameClock#drawn]]
- `EngineConfig.setFps(EngineConfig.SCREEN_RATE)` draws at the refresh rate of the screen of the window.

To see the difference, play at `time scale 0.25`, or give your game few ticks per second for a test
(`EngineConfig.setTps(10)`).

## A world with its own clock

A row of crates paused alone, an enemy slowed down by a spell: give their world a child of the time of the game.

[[example:GameClock#child]]

[[example:GameClock#row]]

A child follows the pause, the freeze and the scale of its parent, multiplied by its own. A game can also give a world
a clock of its own making, an [[api:IClock]] (a replay, the time of a server).

One entity alone, in the same world as the others, needs no clock:
[[api:Entity#setTimeScale(float)|setTimeScale]] multiplies the time of its updates, its script, its animation, its
route and its body.

[[example:GameClock#enemy]]

At 0 it stands still and nothing of it is called, but it is still drawn, hit, and carried by a platform. What it
carries and its particles slow down with it, and its sounds too under a node that follows the time of the game. In its
script: `self:setTimeScale(0.33)`. This speed is not saved: a script that needs it back writes it in `self.saved`.

## From a script

The module `time` reads and drives the time of the game of the engine of the script:

| Function | Effect |
|---|---|
| `time.now()`, `time.delta()` | the time of the game and its last delta, seconds |
| `time.real()` | the real time, seconds |
| `time.pause()`, `time.resume()`, `time.isPaused()` | the pause, from the next tick |
| `time.pause("mygame:dialog")`, `time.resume(…)`, `time.isPaused(…)` | a pause under its own name |
| `time.setScale(x)`, `time.scale()` | the speed of the game |
| `time.freeze(seconds)`, `time.isFrozen()` | a hit stop, in real seconds |

The `dt` given to `update(dt)` is the delta of the clock of the world of the entity: scaled, never 0.

## Debug

| Command | Effect |
|---|---|
| `time` | the real time, the time of the game, its scale, who pauses it, its freeze |
| `time pause`, `time resume` | the pause of the console: the console and the free camera go on |
| `time resume all` | lifts the pauses of the game too |
| `time step 3` | while paused, moves the game by three ticks, then pauses again |
| `time scale 0.5` | half speed |
| `time freeze 0.5` | a freeze of half a second |
| `physics` | the clock of each world: `game`, `child`, paused or not |

## See also

- [Screens over a scene](screens.md): a pause menu, opened, closed and its pause lifted for you.
- [Later: actions, sequences and phases](scheduling.md): what happens in two seconds of the time of the game.
- [Entities](entities.md) and [Entity scripts](entity-scripts.md): the worlds that follow the time of the game.
- [Arcade physics](arcade-physics.md): the fixed steps of the physics.
- [Gamepads](gamepads.md): the rumble.
