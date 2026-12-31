# Combat

A sword that hits a slime, a goblin that hurts the player when it touches it, a lever that a blow switches: in each
case a box of an entity overlaps the box of another one. The package `entities.combat` resolves these overlaps:
a [[api:Hitbox]] says where an entity hits, a [[api:Hurtbox]] says where it can be hit. The engine finds the
overlaps, chooses who is hit, pushes the target and protects it for a while. It keeps no health: the *damage* is a
number whose meaning your game gives.

!!! note "Experimental"
    The package `entities.combat` is experimental: its API may still change.

## A knight and a slime

The categories of collision of your game say who may hit whom. `solid` and `actor` are the engine's; the game adds
its own ([Categories of collision](arcade-physics.md#categories-of-collision)):

[[example:SwordFight#categories]]

The knight has a hurtbox on its body and a hitbox for its sword. Both are components of the entity, so they follow it:

[[example:SwordFight#knight]]

- A hitbox is *active from its addition*: `deactivate()` it until the strike.
- The box is given in units, from the top left corner of the entity (y downward). `new Hitbox()` and
  `new Hurtbox()` take the box of the entity itself; `setFrameBox("hit")` takes the box of the current frame of its
  animation ([Animations](animations.md#points-and-boxes-in-the-world)), so the sword is where the drawing shows it.
- `setMask` limits the hitbox to some categories (all of them by default); `setCategories` gives the categories of a
  hurtbox (`actor` by default). The sword above hits the enemies and never its own knight.

The slime has a hurtbox in the category `enemy`:

[[example:SwordFight#slime]]

When the sword overlaps the slime, `onHit` of the slime is called with a [[api:Hit]], and `onHitLanded` of the knight.
Both hooks exist on [[api:Entity]] and on [[api:EntityComponent]] (the components first). A `Hit` is reused: it is
valid during the call only, copy what you keep. It carries the attacker (`null` for a hit made by a command), the
target, the damage, the name of the attack, the direction, the knockback and the contact point, where a spark goes.

These hooks are not the `onHit` of an arcade body, which tells that a body ran into an obstacle.

## One hit per activation

A hitbox hits each entity once while it is active. A sword active for six ticks does not hit the slime six times:
the damage would then depend on the frame rate. To strike again, `deactivate()` then `activate()`, as `strike()`
does above: a new activation starts, and everything may be hit again. `activate()` on a box already active does
nothing.

With `setFrameBox`, the frame decides: a box that appears in a frame, or a clip launched again, starts a new
activation by itself; so does each turn of a clip that loops.

An attacker out of the [active area](entities.md) hits nothing, and keeps its activation: back in, it does not hit
again what it already hit.

A contact damage is the opposite case, a body that hurts whatever it touches as long as it touches it:
`setRepeat(true)` makes the hitbox hit at each tick instead. What spaces the hits out is the invincibility of the
target (below), not the hitbox.

An entity can have several hurtboxes (a head and a body): a hitbox hits it once, through the first one that overlaps.

## Knockback

`setKnockback(speed, lift, time)` pushes the target when it is hit: `speed` in units per second along the direction
of the blow, `lift` upward, `time` the seconds the push lasts. The direction is the one you give with
`setDirection(x, y)`; without it, away from the attacker, horizontally, by their centers.

The engine sets the velocity of the [[api:ArcadeBodyComponent]] of the target **once**, when the hit is delivered
(multiplied by `setKnockbackScale` of its hurtbox: 0 for a target that is never moved, a boss). A controller that
sets its velocity at each tick would erase the push at once. This is why the slime above asks
`knockbackRemaining()`: while it is greater than 0, the entity leaves its velocity alone. A target without a body
gets the velocity in `hit.knockbackX()` and `knockbackY()` for your game to apply.

## Invincibility

`setInvincibleTime(seconds)` on a hurtbox starts an invincibility after each hit it receives: no hitbox hits it
until it is over, whoever the attacker is. It never shortens a longer one. `setInvincible(seconds)` starts one by
hand (a spawn protection), `isInvincible()` and `invincibleRemaining()` read it: blink the sprite while it lasts.

The times count in the time of the game, and only while the entity is active: they stop in a pause, during a freeze,
and for an entity out of the active area. The invincibility of an entity slowed down alone
([[api:Entity#setTimeScale(float)|setTimeScale]]) lasts longer with it.

Two attackers in the same tick make one hit when the target has an invincibility: the first starts it, the second is
refused. The engine checks each hit again when it delivers it.

## Stop the game on a blow

A hit that lands should weigh. The usual trick is to stop the game for a few frames. The engine does not do it for
you; you freeze the time of the game ([The time of the game](game-time.md)) in the hook:

[[example:SwordFight#hitstop]]

`freeze` counts in real seconds, so the menu and the sounds go on.

## Choose who is hit

The categories are enough for most games. For the rest, give the world of your entities a filter: a
[[api:IHitFilter]] sees a hitbox and a hurtbox and answers whether the hit may happen.

[[example:SwordFight#filter]]

[[api:HitFilters#DEFAULT]] is what the engine uses: the categories, nothing between an entity and what it carries
([[api:Entity#attachTo|attachTo]]), nothing against an invincible target. Start from it and add your rules.

By default a sword reaches a target behind a wall: the boxes overlap. When the bodies of your game are in an
[arcade physics](arcade-physics.md) world, one more filter stops the blows at its walls and its closed doors:

[[example:SwordFight#walls]]

[[api:HitFilters#NotThroughSolids]] looks at the line from the center of the attacker to the place where the two boxes
meet. One-way platforms and actors stop nothing, and an attacker half in a wall, like a saw, still hits what is out
of it.

## In Lua

A script declares its boxes like its body ([Entity scripts](entity-scripts.md#declaring-a-hitbox-and-a-hurtbox)):

[[example:goblin.lua]]

Its fields are the ones of the Java setters, except `repeats` for `setRepeat` (`repeat` is a word of Lua). In `onHit`, `time.freeze(0.06)` is the hit stop; `onHitLanded` is the
other side. `self.hitbox:setBox(x, y, width, height)` moves the box while the game runs: a sword that strikes upward,
then downward. Java places the goblin and gives nothing more:

[[example:LuaGoblin#goblin]]

## Look at it while it runs

| Command | Effect |
|---|---|
| `combat` | the hitboxes and hurtboxes of each world, the invincibilities and knockbacks in progress |
| `combat hit <entity> [damage] [dx dy]` | a hit without attacker on an entity, delivered at the next update of its world |
| `entities draw on` | the boxes drawn: the hitboxes in red (thick while active), the hurtboxes in yellow (dim while invincible or disabled), an arrow along the last hit while the knockback lasts |

`combat hit` is how you try a reaction without an attacker: `onHit` is called with a `null` attacker. Call
[[api:EntityWorld#debugDraw|debugDraw]] in the `display` of your scene to see the boxes
([Entities](entities.md#look-at-it-while-it-runs)).

## See also

- [Entities](entities.md): the world, the hooks and the signals.
- [Entity scripts](entity-scripts.md): the same boxes in Lua.
- [Arcade physics](arcade-physics.md): the categories of collision and the bodies that the knockback moves.
- [Animations](animations.md): the boxes of the frames, where a sword is drawn.
- [The time of the game](game-time.md): the freeze of a hit stop.
