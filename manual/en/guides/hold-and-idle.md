# Hold a button, nobody playing

Two times read from the inputs, without a timer of your own: how long an action has been held, to confirm a choice that
must not be made by accident, and how long nobody has touched anything, to go back to the title.

## Hold to confirm

[[api:IInputs#heldTime|heldTime(action)]] gives the seconds since the action started to be held: 0 at the tick of the
press, and 0 again as soon as it is released. The same reading fills the
[gauge](gauges.md):

[[example:HoldAndIdle#hold]]

- The seconds are real ones: the time runs in a pause and is not slowed down with the game, so it serves in a pause menu.
- It takes an [[api:IInputs]]: give it `inputs.player(1)` for the time of one player
  ([Several players on one screen](local-multiplayer.md)).
- Under the console, a text field or a [screen](screens.md) the action is not held; it starts again from 0 when the
  scene sees it again.
- The answer stays true while the button is held. Keep what was confirmed, as `ready` here, or change of phase.
- A button still held when a scene opens keeps its time. Wait for a first `inputPressed` in a scene that must not
  confirm at once, and after a menu validated by the same button.
- At the tick of the release the time is 0 again. To use it as a quantity, the strength of a throw, keep the one of the
  last tick held.

To know that an action was pressed a few ticks ago, see
[pressedWithin](arcade-physics.md#a-world-and-its-bodies), which counts in ticks of the game.

## Nobody playing

[[api:IInputManager#idleTime|idleTime()]] gives the seconds since the last input of the window, whoever made it:

[[example:HoldAndIdle#idle]]

An input is a key or a button held, a text typed, the wheel or the cursor that moves, a stick or a trigger out of its
dead zone, a finger on a touchpad, and everything simulated by a command or a test. A gamepad that moves (its gyroscope)
is not one: a pad left on a table trembles. The cursor counts over another window too: somebody is there.

The time goes on from one scene to the next. Call [[api:IInputManager#resetIdleTime|resetIdleTime()]] at the start of a
scene that waits: the title reached after thirty seconds without input would else start its demonstration at once. It goes on in
a pause as well: a scene that acts on a player who does nothing calls `resetIdleTime()` while the game is paused.

The time belongs to a window, not to a player: a key alone does not say who pressed it.

## In a script and in a test

A Lua script reads `input.heldTime("arcade:start")` (and a player as second argument), `input.idleTime()` and
`input.resetIdleTime()`.

In a test, `engine.hold(START)` then `engine.step(31)` hold the action for half a second, without window: the first tick
is the press, at 0. The test kit resets
the idle time when it releases the inputs, before each test of a scene.

## See also

- [From the menu to the result](menu-to-result.md): the time held as the strength of a throw, a hint after five
  seconds.
- [Several players on one screen](local-multiplayer.md): the same actions read for each player.
- [The time of the game](game-time.md): the pause and the slow motion these times ignore.
- [Later: actions, sequences and phases](scheduling.md): what to do once everybody is ready.
