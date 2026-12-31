# Later: actions, sequences and phases

A game is full of things that happen later: the shell disappears after two seconds, the title fades then the fight
begins, the next shot waits half a second. The engine gives each scene and each entity a scheduler that calls your code
at the right time, and phases that cut a scene into its moments. What is asked follows the time of the game, and stops
with the scene, the entity or the phase that asked it: nothing is called on something that is gone.

## A duel in three phases

A countdown, a fight, a result, then the countdown again. The phases are named by an enum:

[[example:DuelPhases#enum]]

Each one says what it does when it is entered, at each update and when it is left:

[[example:DuelPhases#phases]]

The scene owns its phases: the engine moves them, and cancels them when the scene is left.

[[example:DuelPhases#scene]]

## Call something later

[[api:Scene#scheduler()|Scene.scheduler()]] is the [[api:Scheduler]] of a scene:

- [[api:Scheduler#after(double,Runnable)|after(seconds, action)]] calls the action once;
- [[api:Scheduler#every(double,Runnable)|every(seconds, action)]] calls it each time the period has passed, until it is
  cancelled. The rhythm is exact: a tick longer than the period calls it once per period passed.

A time of a whole number of ticks ends at its last tick: at 50 ticks per second, a second is 50 ticks, never 51.

Both return a [[api:ScheduledAction]]: [[api:ScheduledAction#cancel()|cancel()]] it,
read its [[api:ScheduledAction#remaining()|remaining()]] seconds, or give it a name for the debug with
[[api:ScheduledAction#named(String)|named]]. What an action asks waits for the next tick at the soonest, even
with 0 second, so an action that asks itself again never blocks the game.

The engine moves the scheduler of a scene, then its phases, then calls `update()`, once the scene is loaded. You have
nothing to call, and nothing to cancel in `unload()`.

## One thing after another

A sequence plays its steps in order: wait, call, play a tweening.

[[example:DuelPhases#sequence]]

- [[api:Sequence#delay(double)|delay]] waits, [[api:Sequence#run(Runnable)|run]] calls an action,
  [[api:Sequence#play|play]] gives the value of a [[api:Tweening]] at each tick, its final value last.
- Nothing starts before [[api:Sequence#start()|start()]], which returns the [[api:ScheduledAction]] to cancel.
- The time a step does not use goes to the next one: ten steps of 0.1 second last one second, whatever the ticks.
- A tweening in a loop never ends, so a sequence refuses it. Play it alone:
  [[api:Scheduler#play|scheduler.play(tweening, value)]] goes on until it is cancelled, and
  [[api:Scheduler#play|play(tweening, value, end)]] calls you when a tweening reached its
  end.

## Phases

[[api:Scene#phases|Scene.phases(EDuel.class)]] gives the [[api:Phases]] of a scene, always the same for an enum.
A scene can have several, one per enum: the phases of the round, those of a boss.

- [[api:Phases#go|go(phase)]] leaves the current phase and enters the new one: `onExit`, then `onEnter`. Asked by a
  callback of the phases, the change is done when that callback returns, in the same tick, so the rest of your method
  still runs in the phase it began in; asked twice, the last one wins.
- [[api:Phases#scheduler()|phases.scheduler()]] is the scheduler of the current phase. What it holds is cancelled when
  the phase is left: a title that still fades never goes on into the next phase.
- [[api:Phases#elapsed()|elapsed()]] is the time spent in the phase, enough for a limit:

[[example:DuelPhases#fight]]

Two shells can land at the same tick. When a hit ends the phase at once with `go`, the second one is judged in the next
phase: count the hits where they land, and decide in `onUpdate`, which sees them all at the next tick. A draw is then
a draw.

`onExit` is the place to remove what the phase put in the world: the shells still flying at the end of the fight.

It is not called when the scene is left in the middle of a phase: release in `unload()` what the scene made, as
always. From then on `go` does nothing, even when `unload()` removes an entity that asks it. Phases also work without a scene: make them with `new Phases<>(EDuel.class)` and move them with
[[api:Phases#update(float)|update(seconds)]].

## The wait between two shots

A [[api:Cooldown]] is ready at first, then again some time after each use:

[[example:DuelPhases#cooldown]]

There is nothing to update: it compares the time of its clock. [[api:Cooldown#progress()|progress()]] goes from 0 to 1,
for a [gauge](gauges.md); [[api:Cooldown#reset()|reset()]] makes it ready at once, for a bonus, and
[[api:Cooldown#reduce(float)|reduce(1)]] takes a second off the wait going on: the gauge jumps forward, the next waits stay
whole. It follows the time of the game;
`new Cooldown(seconds, clock)` takes another clock.

## An entity that acts later

Each [[api:Entity]] has its own [[api:Entity#scheduler()|scheduler()]], usable from its constructor:

[[example:DuelPhases#entity]]

It is moved by the updates of the entity, before its components, and cancelled as soon as the entity is removed. Out of
the active area of its world the entity is not updated, so its actions wait with it. A `Cooldown` follows its clock and
goes on.

## An action that a save keeps

An action asked by `after` or `every` is lost with its entity, its scene and the game. One that must survive (a door that
shuts, a shop that fills again) is declared under a name by [[api:Scheduler#saved(String,Runnable)|saved]], each time
its owner starts:

```java
final class Door extends Entity {
    private SavedAction shut;

    @Override
    protected void onAwake() {
        shut = scheduler().saved("shut", this::shut);
        if (shut.isPending())
            showOpen();
    }

    void open() {
        showOpen();
        shut.after(3);
    }
}
```

The declaration is enough to go on: when the room is entered again, or a saved game loaded, the action waits for the time
it had left. A [[api:SavedAction]] waits once at a time: a new `after` or `every` replaces the old one.

- For an entity of a map, the world keeps it with [the state of the entity](entities.md#what-the-world-remembers). An
  entity made by the code has no identifier: `saved` is refused.
- For a scene or a scheduler of your own, say where: `scheduler().keepIn(save.get(TIMERS))` in `launch`, before the
  declarations, where `TIMERS` is an [object of your save](saves.md#what-a-save-holds) that holds a
  [[api:SavedActions]].
- `cancel()` and `cancelAll()` take it out of the save. Tweenings and sequences are never saved.

## In a pause

The scheduler and the phases of a scene follow [the time of the game](game-time.md): in a pause or a hit stop nothing is
called, `onUpdate` included, and a slow motion slows them down. So read the key that ends the pause in the `update()` of
the scene, never in a phase. For a menu that moves in the pause, make a scheduler in real time and call its `update()` at
each tick:

```java
Scheduler menu = new Scheduler(Engine.current().time().real());
```

## When an action fails

An action that throws is not called again. The exception then follows the rule of its owner: the entity is removed from its
world with an ERROR, the scene stops its engine, as for an exception in `update()`.

## Debug

| Command | Effect |
|---|---|
| `scheduler` | the pending actions of the scene and the seconds left, the current phase and its actions |
| `scheduler go FIGHT` | leaves the current phase and enters this one, as `phases.go` does (`Type.FIGHT` when several enums have it) |
| `entities info <entity>` | among the rest, the pending actions of the entity |

## See also

- [From the menu to the result](menu-to-result.md): the phases of a whole small game.
- [The time of the game](game-time.md): pause, slow motion, hit stop, clocks.
- [Several players on one screen](local-multiplayer.md): who plays the duel, and the pause of a pad unplugged.
- [Entities](entities.md): their updates and their removal.
- [Scene life cycle](../concepts/scene-life-cycle.md): when a scene starts and ends.
- [Entity scripts](entity-scripts.md): `self:after` and `self:every`, the same idea in Lua, saved or not.
