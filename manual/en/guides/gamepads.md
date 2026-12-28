# Gamepads

Read the gamepads of your players, show the right button in your prompts, make the pads rumble, and aim with the
gyroscope. The engine reads every gamepad SDL knows (Xbox, PlayStation, Switch, 8BitDo and many more) through SDL3,
names the buttons by their place on the pad, and combines the rumble of your effects for you.

## Minimal example

Bind your actions and axes in a plugin, as for the keyboard:

[[example:GamepadFeedback#controls]]

Add the plugin to the configuration of your game:

[[example:GamepadFeedback#config]]

A scene then reads `JUMP` and `AIM_X` from its input manager: the keyboard, the stick and the gyroscope all feed them.

## Buttons and axes

The buttons are constants of [[api:Gamepad]]: `BUTTON_SOUTH`, `BUTTON_EAST`, `BUTTON_WEST`, `BUTTON_NORTH` for the four
face buttons, then `BUTTON_START`, `BUTTON_LEFT_SHOULDER`, the directional pad, the paddles of the pads that have them,
`BUTTON_TOUCHPAD`... They are named by their place, not by what is printed on them: the bottom button is the one your
players reach first, whatever their pad.

The axes are `AXIS_LEFT_X`, `AXIS_LEFT_Y`, `AXIS_RIGHT_X`, `AXIS_RIGHT_Y` (-1 to 1, y positive downward, a radial dead
zone applied) and `AXIS_LEFT_TRIGGER`, `AXIS_RIGHT_TRIGGER` (0 to 1).

Bind them with [[api:InputGamepadButton]], [[api:InputGamepadAxis]] (an axis used as a button) and [[api:AxisGamepad]].
A binding has no player: the action read by the game reads any pad, the same action read by
[[api:IInputManager#player(int)|inputs.player(1)]] the pad of that player.

## Players

[[api:GamepadManager]] gives each connected pad the lowest free player. A pad that comes back takes its slot and its
player again. The player LED of the pads that have one (Switch, PlayStation 3) shows the player.

A player whose pad is unplugged or out of battery has *lost* it:
[[api:GamepadManager#isGamepadLost(int)|isGamepadLost(player)]] is true until they have a pad again, theirs or another.
Read it to pause the game; if the player goes on with the keyboard, say it with
[[api:GamepadManager#forgetLostGamepad(int)|forgetLostGamepad(player)]]:

[[example:PauseMenu#unplugged]]

Two players on one screen, a "press a button to join" screen, a pad unplugged during a match:
[Several players on one screen](local-multiplayer.md).

## The label of a button

Name the action, not the button: [[api:IInputs#text(InputAction)]] gives the input that starts it on the device the player
used last, as they know it, in English. The prompt says "Space" as long as they use the keyboard, "Cross" as soon as they
take a PlayStation pad, and it stays right when the binding changes.

[[example:GamepadFeedback#prompt]]

Read from the inputs of a player (`inputs.player(1)`), it follows the devices of that player. Make the text again when
[[api:IInputs#textsVersion]] changes, not at each tick. [[api:IInputs#texts]] gives every input of the action on that
device, and [[api:IInputs#text(InputAction,IInputDevice)]] the one of a device you choose, for a screen that shows the
keyboard and the pad side by side.

Without an action, [[api:Gamepad#buttonText(int)]] names a button of a pad: "A" or "Cross", but also "Menu", "Options" or
"+" for `BUTTON_START`. [[api:Gamepad#axisText(int)]] does it for the triggers and the sticks: "RT", "R2", "ZR". Neither
is ever empty: a pad that is not known gives the usual name.

To show an image, or to translate the names, choose by [[api:Gamepad#buttonLabel(int)]], what is printed on a face
button, and [[api:Gamepad#getType]], the model.

## Rumble

A pad rumbles with two motors: the low frequency one, heavy, on the left, and the high frequency one, light, on the
right. Xbox One and Series pads also have a motor in each trigger ([[api:Gamepad#rumbleTriggers]]).

[[example:GamepadFeedback#rumble]]

- **Effects combine**: several effects play at once, each motor takes the strongest one. A purring engine keeps
  running under the knock of a hit.
- **Handles**: [[api:Gamepad#rumble]] gives a handle to stop one effect early ([[api:Gamepad#stopRumble(int)]]); 0
  means the pad cannot rumble. [[api:Gamepad#canRumble]] and [[api:Gamepad#canRumbleTriggers]] tell what a pad has.
- **Real time**: the durations count in real time, so a slow motion does not stretch them; the pause of the time of
  the game holds them (below), a freeze does not.
- **Fade**: the last argument fades the effect out linearly over its last seconds.
- **Silenced on its own**: the pads stop rumbling while no window of your game has the focus, when a pad leaves (its
  effects end with it), and when the engine stops. The rumble is sent again every half second with a short duration,
  so a frozen game does not leave a pad rumbling.

When the time of the game pauses ([The time of the game](game-time.md)), the pads stop rumbling and the effects wait,
then play on from where they were when it resumes: nothing to do. A pause of your own, outside that clock (a
cutscene that holds the effects), uses the manager; the pause of the time of the game never lifts it:

[[example:GamepadFeedback#pause]]

## The setting of the player

Some players do not want any rumble, others want it softer.
[[api:EngineOptionKeys#RUMBLE|EngineOptionKeys.RUMBLE]] is an [option of the engine](player-options.md), from 0 to 1,
that scales every rumble and is kept for the next runs: put its slider in your options.
[[api:GamepadManager#setRumbleScale(int,float)|setRumbleScale(player, scale)]] adds the choice of one player, which
your game keeps itself:

[[example:GamepadFeedback#options]]

The command `option set mightylib:gamepads.rumble 0.5` changes the option while you test.

## Gyroscope and accelerometer

The Switch Pro, the Joy-Con, the DualShock 4 and the DualSense measure their turns. The sensors are off by default,
since they cost battery: turn them on for every pad, or for one with [[api:Gamepad#setSensorsEnabled]].

[[example:GamepadFeedback#sensors]]

- [[api:Gamepad#getGyroDelta(EGyroAxis)]] gives the angle the pad turned during the tick, in radians: every sample the
  pad sent is counted, so no turn is lost, whatever the rate of the pad and of your game. This is what aiming uses.
- [[api:Gamepad#getGyro]] gives the last rotation speed (radians per second), [[api:Gamepad#getAccel]] the last
  acceleration (meters per second squared, gravity included).
- [[api:AxisGamepadGyro]] turns an axis of rotation ([[api:EGyroAxis]]: pitch, yaw, roll) into an input axis, as in the
  minimal example. It neither smooths nor corrects the drift.

## Light and touchpad

The PlayStation 4 and 5 pads have a color light ([[api:Gamepad#setLightColor]], kept when the pad reconnects) and a
touchpad: [[api:Gamepad#getTouchpadFinger]] gives where each finger is, from 0 to 1 from the top left corner. Its
click is `BUTTON_TOUCHPAD`.

## SDL and GLFW

The engine reads the pads through SDL3, which knows the most pads and their features. If SDL cannot start (its native
library missing for a platform), the engine says so in its log and reads them through GLFW: buttons and axes only. Choose
it yourself with [[api:EngineConfig#setGamepadBackend]] or, when launching, `-Dmightylib.gamepads=sdl`, `glfw` or `none`.

- **Unknown pads**: a joystick without a gamepad mapping is listed but reports nothing. Add its line of
  SDL_GameControllerDB with [[api:GamepadManager#addMappings]]; a `gamecontrollerdb.txt` at the root of your resources
  replaces the one of the engine.
- **PlayStation 3 pads on Windows** need a driver that lets SDL talk to them (DsHidMini); with the driver of Windows they
  are seen but send nothing.
- **Trigger rumble on Windows** goes through the raw input of SDL; the environment variable `SDL_JOYSTICK_RAWINPUT=0`
  goes back to XInput (no trigger rumble) if a pad misbehaves.

## Testing without a pad

A virtual gamepad works like a real one, rumble and sensors included, and can be of any model: the command
`gamepad connect --type ps5` in the console, or [[api:GamepadManager#connectVirtual(EGamepadType)]] in a test. The
commands `gamepad <id> button`, `axis`, `gyro`, `touch` move it; `gamepad list` shows what each pad reads and how
strongly it rumbles. See the [commands](../reference/commands.md).

## See also

- [Several players on one screen](local-multiplayer.md): join, play with a pad each or on a shared keyboard.
- [Options of the player](player-options.md): the slider of the rumble, kept for the next runs.
- [Keys and buttons of the player](player-controls.md): let the player change the buttons.
- [Tweak values in game](tweak-values.md): try aiming speeds while the game runs.
- [Demo scenes](../reference/demo-scenes.md): `Gamepads2D` shows all of this with your own pads.
