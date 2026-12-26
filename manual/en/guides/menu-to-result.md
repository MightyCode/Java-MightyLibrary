# From the menu to the result

A small game is a menu, a turn to play, a result, and the menu again. The engine has a piece for each; this guide puts
them together in one scene, a stone thrown in a wind, and shows what to watch where they meet.

[[example:StoneThrow#phases]]

The [phases](scheduling.md) say where the game is, one value of an `enum` at a time. Each menu is a
[[api:TextMenu]] updated and drawn in its phase only, so the other one hears no key. The menu of the result is put back on
its first entry when it opens: it would else keep the last choice.

## A strength given by the time a key is held

[[example:StoneThrow#strength]]

- **Wait for a press of this phase.** The key that validated *Play* is still down when the player starts to aim, and
  [[api:IInputs#heldTime|heldTime]] goes on counting from there. `charging` begins with an `inputPressed`.
- **Keep the strength while the key is down.** At the tick of the release, the time held is 0 again.
- **Forget the charge in a pause.** This time is the real one: it would grow under a pause menu drawn by the scene, and
  the strength would jump at the end of the pause. Under a [screen](screens.md) it starts again from 0, but a key released
  meanwhile is never seen released. If your game pauses, put `charging` back to `false`.

The gauge to draw is `strength`, from 0 to 1: a [[api:GaugeRenderer]] takes it as it is (see [Gauges](gauges.md)).

## A hint for a player who does nothing

[[example:StoneThrow#hint]]

[[api:IInputManager#idleTime|idleTime()]] counts since the last input of the window, whatever the scene shows. Call
[[api:IInputManager#resetIdleTime|resetIdleTime()]] when the wait begins, as `startToAim` does. A game that passes the
turn after a longer time calls it during a pause too: a player away at the pause menu must not lose their turn.

[[api:Text#setText|setText]] does nothing for the words already shown, so the scene gives them at each tick.

## The same game again

[[example:StoneThrow#seed]]

What counts for the game is drawn from [`random().game()`](random.md). Putting the seed back puts these draws back to
their start: *Same wind again* gives the same wind. The next seed is itself drawn, so a whole evening can be replayed from
the first one.

Shown on the screen, the number lets two players compare the same game.

## See also

- [Text menus](text-menus.md): entries disabled or hidden, sounds, a menu read by one player.
- [Hold a button, nobody playing](hold-and-idle.md): hold to confirm, go back to the title.
- [Random draws](random.md): one stream per use, saves, tests that replay a game.
- [Scrolling backgrounds](scrolling-backgrounds.md): clouds at the speed of the wind.
- [Several players on one screen](local-multiplayer.md): one turn per player, each with their device.
