# Particles

Rain, smoke, sparks, the debris of an explosion, the tracks left on the ground: hundreds of small images that are born,
move, fade and end. You describe an *effect*, in a file or in Java, and the engine plays it. Particles are values in
arrays, not objects: thousands of them cost one draw and allocate nothing once your scene is stable.

!!! note "Experimental"
    The packages `graphics.particles` and `resources.particles` are experimental: their API may still change.

## A first effect

[[example:RainyYard#scene]]

- [[api:EntityWorld#particles|EntityWorld.particles()]] gives the particles of a world of entities. They move in the
  `update()` of the world, stop with its clock, and are drawn by its `draw()`, between its entities.
- [[api:Particles2D#stream(ParticleEffectData,float,float)|stream]] starts an emitter that lasts, and returns the
  [[api:ParticleStream]] you move, stop and close.
- [[api:Particles2D#burst(ParticleEffectData,float,float)|burst]] plays an effect once. An emitter without end is refused
  there: it would never stop. Give it a `duration`, or play it with `stream`.
- Both check everything before a particle is born, and refuse by an `IllegalArgumentException` that says why (an effect
  that is not loaded, for example).

[[api:ParticleOptions]] places an effect: its layer and depth, its turn, its scale, a tint, a speed added to every
particle (the speed of what throws them).

## The file of an effect

An effect is a file `.particles` anywhere in your resources, named by its file name. Its emitters are played together:

[[example:assets/yard/particles/rain.particles]]

A number is a fixed value. `[min, max]` is always drawn at random for each particle. What changes over the life of a
particle (`scale`, `color`, `alpha`) takes keys `[time, value]`, the time from 0 (birth) to 1 (end). Angles are in
degrees, 0 to the right, 90 downwards.

| Field | What it does |
|---|---|
| `burst` | particles born at once when the emitter starts |
| `rate`, `duration` | how likely a birth is: particles per second on average, and for how long (without end by default) |
| `regular` | `true` for births at equal intervals instead of by chance |
| `warmUp` | seconds already played when a stream starts, 10 at most: the rain already falls |
| `shape` | where they are born: `point`, `circle` (`radius`), `rectangle` (`width`, `height`), `line` (`from`, `to`) |
| `lifetime` | seconds, or `"infinite"` |
| `speed`, `direction`, `drag` | how they move |
| `gravity` | `{ "x": 0, "y": 400 }`; an axis can be `[min, max]`, so that each particle falls at its own pace |
| `size`, `scale`, `rotation`, `spin` | their width, what multiplies it over their life, their turn |
| `color`, `alpha` | `"#RRGGBB"` or `"#RRGGBBAA"`, it tints the image |
| `texture`, `regions` | the image: a texture, or one of its regions `[x, y, width, height]` drawn at random |
| `animation`, `clip` | or a clip of a set of animations, played by each particle |
| `blend`, `light` | `additive` for sparks and fire; `none` for what shines in the dark |
| `layer` | added to the layer you give when you play the effect |
| `capacity`, `whenFull` | how many live together, then `refuse` (default) or `replaceOldest` |
| `collision`, `bounce` | against the grid: `die`, `stop`, `bounce` |
| `space` | what they are placed from: `world`, `local`, `frame` |
| `then` | the emitter that starts where each particle ends |

A `rate` is a chance, not a beat: at each moment a particle may be born, and the value says how likely it is. With a
`rate` of 0.5, one is born every two seconds *on average*, sometimes two in a row, sometimes none for five seconds. Two
emitters of the same `rate` therefore never beat together. The count of particles varies a little too: give the
`capacity` some room above `rate` times `lifetime`. When the interval matters (tracks left by a wheel, drops that fall
in rhythm), write `"regular": true`, and for an exact count, a `burst`.

Every error names the file and the place (`emitters.drop.lifetime`). Save the file while the game runs and the effect
changes at once: the particles alive keep what was drawn at their birth.

Without texture, a particle is a square of its color. The particles receive the [2D light](lighting-2d.md) as your
sprites do.

## One effect, several images

The pieces of a broken object differ only by their image. Write one effect, and choose the image when you play it, with
the [[api:ParticleOptions]]:

- [[api:ParticleOptions#clip|clip("wheel")]] plays this clip of the set of animations of the emitter instead of its
  own;
- [[api:ParticleOptions#region|region(2)]] gives every particle the third region of the emitter, instead of one drawn at
  random.

[[example:ScrapPieces#burst]]

An emitter without this clip or this region keeps its image, and a `then` without image keeps the one of the particle it
follows: the wheel lands as a wheel. When no emitter has it, `burst` and `stream` throw an
`IllegalArgumentException`.

## Hit the walls

With a `collision`, the center of a particle is stopped by the solid cells of the grid of your
[physics](arcade-physics.md), the boxes of a partial cell included, and by the top of a one-way cell. A world of
entities reads the grid of its physics (`setPhysics`); otherwise call
[[api:Particles2D#setGrid(IArcadeGrid,float)|setGrid]]. A fast particle does not cross a wall. The bodies and the moving platforms are not
seen.

`"collision": "die"` with `"then": "splash"` makes the drop splash where it lands. The follow-up takes the place, the
turn, the tint, and unless it has its own the size and the image of the particle that ended.

## Follow an entity

[[api:ParticleComponent]] carries a stream with an entity: a smoke, a trail. It follows the entity, at its layer and its
depth, and sleeps with it out of the active area. When it wakes, the particles it would have are there: those born during the last
`warmUp` seconds, as if it had never slept. Its `burst` is not played again, and its `duration` went on. When the entity leaves, its particles end their life where they are.
Those of an emitter in `"space": "local"` move with the entity, and leave with it.

A script declares it, and plays effects with `self:burst` or `entities.burst`. The effects named in the text of the
script are loaded with it:

[[example:assets/yard/scripts/lamp.lua]]

## Fill an area

Dust in a room, a mist over a pond, the steam of a grating: particles born all over a rectangle, as dense in a small
room as in a large hall. Write the effect for *one square unit*, then give it the area when you play it:

[[example:assets/marsh/particles/fog.particles]]

- **An object of the map**: a rectangle in Tiled, no code
  ([Tiled maps](tiled-maps.md#particles-in-the-map)).
- **A script**: `components = { particles = { effect = "fog", fill = true } }` fills the box of the entity.
- **Java**: [[api:ParticleComponent#setFill|ParticleComponent.setFill(true)]] fills the entity, and
  [[api:ParticleOptions#fill|ParticleOptions.fill(width, height)]] or
  [[api:ParticleStream#setFill|ParticleStream.setFill]] a rectangle around the place of the effect.

The rectangle replaces the `shape` of the emitters. Their `rate` and their `burst` are multiplied by its area, in square units
of the world: a `rate` of 1 over a room of 20 by 10 gives about 200 births per second, and with a `lifetime` of 5 seconds, a
thousand particles. If one unit of your world is one pixel, the same effect needs a much smaller `rate`.

You do not have to count the `capacity`: a group grows for the particles of an area, up to 16 384. Above, births are refused
and a warning says how many particles your areas ask for: lower the `rate` or the `lifetime`.

Give the effect a `warmUp` as long as its longest `lifetime`: the room is full as soon as it appears.

## Leave marks on the ground

A mark is a particle that never ends nor moves: an infinite lifetime, a capacity, and `replaceOldest` so that the
oldest gives its place. If the ground scrolls, give it a [[api:ParticleFrame2D]] that moves with the ground, and place
the emitter in the space `frame`. The [[api:Scroll2D]] of the ground drives the frame (see
[Scrolling backgrounds](scrolling-backgrounds.md)); you can also move it yourself with
[[api:ParticleFrame2D#setPosition|setPosition]]:

[[example:MarksOnTheGround#marks]]

[[api:ParticleFrame2D#teleport|teleport]] moves the frame at once, for a ground that wraps around: the marks jump with
it instead of sliding there. For debris that fly over a character, then lie under it, use two emitters: the first with
`"layer": 1` and `"then": "mark"`, the second with `"layer": -1`.

## Build an effect in Java

The builders give the same effect as a file. They also take what a file cannot: a shape and a behavior of your game.

[[example:Fireflies#shape]]

[[example:Fireflies#behavior]]

[[example:Fireflies#scene]]

- An [[api:IEmissionShape]] says where a particle is born and where it goes. Draw from the `Random` it receives alone:
  the same seed then gives the same picture at each run. It is the stream `effects()` of the engine
  ([Random draws](random.md)), or the generator given to [[api:Particles2D#setRandom|setRandom]].
- An [[api:IParticleBehavior]] receives every particle of a group at each step, after the engine moved them. Keep no
  state per particle in it. If it throws, the error is logged once and its emitter stops; the others go on.
- A scene without entities makes its own [[api:Particles2D]], updates it, draws it and unloads it. To draw your own
  sprites between its layers, call [[api:Particles2D#drawLayers|drawLayers]].
- Angles are in radians in Java.

An effect made by the code finds the textures its emitters name once it is added to the resources
(`Resources.addResourceAndSetUp`). Given as it is, like here, it draws plain squares.

## Order and cost

The particles of one emitter that share a layer, a depth and a frame are one *group*: simulated together, drawn at
once, from the oldest to the newest. A sprite is before or after the whole group, never between two of its particles.
At the same layer and depth, the particles are drawn after the entities.

The images chosen by the options do not split a group: its `capacity` is shared by all of them, so count the pieces
of every image together. The groups that [fill an area](#fill-an-area) grow by themselves.

The memory of a group is its `capacity`, twice that with `replaceOldest`, taken at its first particle. Once the group
is empty, the next groups of its emitter use it again; it is given back when the particles are unloaded. A full emitter
refuses the births: look at the count before you raise the capacity.

The command `particles` lists the groups (alive, capacity, peak, refused), and `particles burst chips 200 100` tries an
effect without code, loaded first if nothing did. `stats` gives the time of the simulation in `particles2D`.

## See also

- [Animations](animations.md#with-entities): one clip played once, as an entity.
- [2D lighting and shadows](lighting-2d.md): what lights the smoke and not the sparks.
- [Entity scripts](entity-scripts.md): the scripts that play the effects.
- [The time of the game](game-time.md): pause or slow down a world and its particles;
  [[api:ParticleStream#setTimeScale(float)|setTimeScale]] slows down one stream alone, its particles already born too.
