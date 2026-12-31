# Several players on one screen

Let two players share a keyboard, take a gamepad each, or mix both, with one set of actions. The game asks "does this
player go up?" and never which key or which pad says so: who plays with what is decided once, on the screen where the
players join.

## The controls

Declare each action once, with the keys of every player and the gamepad:

[[example:LocalMultiplayer#controls]]

- An [[api:InputScheme]] is a set of keys that is given to a player as a whole: here, a half of the keyboard.
  `on(scheme, binding)` puts a binding in it. A key in no scheme belongs to player 0.
- A gamepad needs no scheme: the binding is written once, and each player reads their own pad.
- The number given to `scheme` is its first player, for a game that starts without asking anything.

There is no `player2_up`: a copy of the actions for each player would have to be bound, shown and saved twice.

## Reading a player

[[api:IInputManager#player(int)|inputs.player(n)]] reads the same actions for one player, numbered from 0. It is an
[[api:IInputs]], as the input manager itself: a controller that receives one does not know who drives it.

[[example:LocalMultiplayer#paddle]]

Read an action either with a player or without, not both: the memory of the presses is kept apart for each of them.

## Buttons of their own

When the players may [change the controls](player-controls.md), each half of the keyboard already has its own keys in the
page. The gamepads share one choice, unless you give one to each player:

[[example:LocalMultiplayer#own-buttons]]

[[api:InputsSection#gamepad(int,String)|gamepad]] takes a player and the name the page shows. The buttons are still
declared once, in the actions: they are the defaults of everyone. A button changed by the left player stays the same for
the right one, and both may use the same button for two different actions, since they never hold the same pad. The choice
follows the player, not the pad: it is there again with another gamepad.

In your code, [[api:InputGroup#gamepad(int)|InputGroup.gamepad(0)]] names the buttons of the first player.

## Press a button to join

At first every gamepad has a player and every scheme its first one. A screen where players join frees them all, so that
the first device used becomes player 0:

[[example:LocalMultiplayer#open]]

[[api:IInputManager#joining|joining(action)]] then gives the device without player that starts the action at this tick,
or `null`. Give it to a player with [[api:InputPlayers#assign|assign]]: the next call answers the next device, so two
players who press at the same tick both join.

[[example:LocalMultiplayer#join]]

The player who joins sees the press that made them join: if the same action also shoots, wait for the start of the match
to read it.

Keep the device each player joined with, and ask [[api:InputPlayers#playerOf|playerOf]] whether it is still theirs. The
list [[api:InputPlayers#schemes|schemes(0)]] is not the answer: the keys in no scheme
([[api:InputScheme#KEYBOARD_MOUSE]]) stay with player 0, who is never without device there.

## A device lost during the match

A pad out of battery has no player any more, and with the automatic assignment off it comes back without one: the same
player, or somebody else with another device, presses the button again. The same two methods serve, with
[the time of the game](game-time.md) paused meanwhile:

[[example:LocalMultiplayer#lost]]

- Read the arrivals in `update()`: it is called in a pause, unlike the [phases and the scheduler](scheduling.md) of the
  scene and the worlds of entities.
- The pause has [its own name](game-time.md#several-pauses-at-once): a menu opened meanwhile, or the command
  `time pause`, neither lifts it nor is lifted by it.

Without a screen to join, when the gamepads take their players on their own, ask
[[api:GamepadManager#isGamepadLost(int)|isGamepadLost(player)]] instead: it is true until this player has a pad again.
See [Gamepads](gamepads.md#players).

## Leaving the screen

The players belong to the engine, not to the scene. Give the devices back in `unload()`:

[[example:LocalMultiplayer#close]]

[[api:InputPlayers#reset|reset()]] gives the schemes back to their first player, and
[[api:GamepadManager#setAutoAssign|setAutoAssign(true)]] gives the lowest free player to each pad that has none.
[[api:GamepadManager#compactPlayers|compactPlayers()]] then closes the holes: if the first player left with their pad,
the second one becomes the first, and drives a menu that reads player 0.

To keep the players for the next scene, the match after the lobby, give them back when the match is over instead.

## Make the right pad rumble

The rumble goes by player too: [[api:GamepadManager#rumble(int,float,float,float)|gamepads.rumble(player, low, high, seconds)]]
does nothing for a player on the keyboard. See [Gamepads](gamepads.md#rumble).

## Testing alone

| Command | Effect |
|---|---|
| `gamepad connect` | plugs a virtual gamepad and gives its number, 16 for the first one |
| `gamepad 16 button SOUTH` | presses a button of it |
| `gamepad disconnect 16` | unplugs it, to try a device lost |
| `input players` | who has which scheme and which gamepad |
| `input hold up 1` | holds an action for player 1, with or without a device |

In a test, `engine.player(1).hold("up")` holds an action for player 1, without window either. Joining needs a device, so
a window: a scene test with [[api:GamepadManager#connectVirtual()]].

## Limits

- Two keyboards plugged to the computer are one keyboard: the system does not tell them apart.
- By default the interface has no player: any device moves in it. A [text menu](text-menus.md#one-menu-per-player) or a
  [group of elements](gui-navigation.md#the-actions) can be read by one player; the typing in a text field is always
  that of the keyboard of the window.

## See also

- [Gamepads](gamepads.md): the buttons, their labels, the rumble.
- [Later: actions, sequences and phases](scheduling.md): the countdown once everybody is there, the rounds.
- [Effects that play once](animations.md#with-entities): the burst of a hit.
- [Demo scenes](../reference/demo-scenes.md): `Duel2D`, a duel played this way.
