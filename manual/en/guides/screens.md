# Screens over a scene

A pause, a confirmation, the options, an inventory: something opens over the game, takes the keys, and gives them back
when it closes. A [[api:Screen]] is that. A scene has a stack of them, drawn over it: the last one opened is on top and
reads the inputs, the scene and the screens below wait.

## A pause in one line

[[example:PauseMenu#pause]]

[[api:ScreenStack#setPauseScreen(Supplier<? extends Screen>)|setPauseScreen]] takes what makes the pause. The scene reads no key for it:
Escape or the Start button of a gamepad ([[api:MenuActions#PAUSE]]) opens it when no screen is open, and closes it. The
time of the game is paused in between. Over a screen that leaves the game running, Start opens it too
([below](#a-screen-that-leaves-the-game-running)).

A [[api:MenuScreen]] is a title, a message and entries, all optional, in the middle of the screen over a black veil.
Validated, an entry closes the screen, then runs its action;
[[api:MenuScreen#addKeepingOpen|addKeepingOpen]] leaves it open, to put another screen over it:

[[example:PauseMenu#confirmation]]

*Stay* closes the confirmation, and the pause is there again with *Leave* still selected.

An entry may also change the scene. Its screen is then drawn until the scene is left, so the image that stays while the
next one loads still shows the menu. The same holds for every screen closed in the tick that asks for another scene.

The screen is centered with its message, so a message that changes while it is open would move the entries under the
mouse. [[api:MenuScreen#setMessageLines|setMessageLines(1)]] keeps the height of one line for it, even when it is empty.

To open the pause as well when the player goes to another program:

[[example:PauseMenu#focus]]

Coming back closes nothing: the player resumes when they are ready. A second window of the game, or the console in its
own window, does not count as another program.

That one follows the pause of the scene: no pause, nothing opened. When Start means something else for a moment, the
"ready" before a match, [[api:ScreenStack#setFocusLostScreen(Supplier<? extends Screen>)|setFocusLostScreen]] gives a
pause that only opens for a player who is away, even if they were before the call.

The game opens the pause too: `screens().openPause()` opens the one of the scene as the player would, and does nothing
when an open screen already stops the game. Given a screen, [[api:ScreenStack#openPause(T)|openPause(screen)]] opens that one, to say
what happened, and Start closes it as well:

[[example:PauseMenu#unplugged]]

Call it from `update()`. [Gamepads](gamepads.md#players) tells more about a lost gamepad.

## What the scene does meanwhile

Its `update()` is still called, and it is still drawn. It has nothing to test, because two things change for it:

- **It sees no input**, neither a key nor the mouse nor a gamepad, and the typing in one of its text fields ends. The
  press that closes a screen is forgotten too, and the button that validates, goes back or pauses is read released
  until the player lets it go: the Space that validates *Resume* neither jumps nor starts to shoot. Everything else is
  seen at once: a direction still held, or the shot under another finger. The same holds from a scene to the next one.
- **The time of the game is paused**, so its worlds, its scheduler and whatever reads that time stop:

[[example:PauseMenu#update]]

The pause has [its own name](game-time.md#several-pauses-at-once): closing a menu never resumes a game that a dialog
paused.

### A screen that leaves the game running

A bag or a map can let the game go on behind it: [[api:Screen#setPausesGame|setPausesGame(false)]]. The player can still
be called away meanwhile, so the pause opens over such a screen, with Start or when the player goes to another program.
Once the pause is closed, the screen is there again with the same element selected. Escape closes the screen first: the
next one opens the pause.

## A screen of your own

Extend [[api:Screen]] for another layout. Its hooks are those of a scene:

[[example:PauseMenu#bag]]

[[api:Screen#group|group()]] is a [group of elements](gui-navigation.md) that the screen updates, draws and unloads, and
that rests while another screen is over it. What you draw besides goes in `display()`, with
[[api:Screen#screenCamera2D|screenCamera2D()]]; what you created in `launch()` is released in `unload()`. Then open it:

[[example:PauseMenu#open]]

- The changes are applied at the end of the tick, so the same press never opens then closes a screen.
- A screen opens once. Make another one the next time: it starts as new.
- Going back (Escape, the east button) calls [[api:Screen#back|back()]], which closes the screen. Override it to ask for a
  confirmation, or call [[api:Screen#setClosesOnBack|setClosesOnBack(false)]] for a question that must be answered.
- [[api:Screen#setHidesBelow|setHidesBelow(true)]] hides the screens below, not the scene: options over a pause.
- The cursor of the mouse is shown while the screen is on top, even in a game that hides it, and hidden again after.
  Call [[api:Screen#setShowsCursor|setShowsCursor(false)]] for a dialog that only reads keys.
- [[api:Screen#setInputs|setInputs]] gives the screen to [one player](local-multiplayer.md). Everyone drives it
  otherwise. A screen that reads actions in `update` asks them to [[api:Screen#drivers|drivers()]], which follows this
  choice; `inputs()` is always the whole window.
- The screens still open when the scene is left are closed with it.

## Credits, a history: texts that roll

A [[api:RollingScreen]] goes up by itself over a dark veil, from the middle of the screen, and closes when all of it is
out:

[[example:PauseMenu#credits]]

Down held makes it six times faster, Up held brings it back; Escape, Enter or a click closes it. It follows the real
time, so it rolls while the game is paused. [[api:RollingScreen#setSpeed|setSpeed]],
[[api:RollingScreen#setHeldFactor|setHeldFactor]] and [[api:RollingScreen#setStart|setStart]] change its movement,
[[api:RollingScreen#setFont|setFont]], [[api:RollingScreen#setFontSize|setFontSize]] and
[[api:RollingScreen#setTextColor|setTextColor]] its look. With
[[api:Screen#setClosesOnBack|setClosesOnBack(false)]], only its end closes it.

Once Up is released, the content goes up again. For a long text, let the player read at their own pace:
[[api:RollingScreen#setStopsOnUp|setStopsOnUp(true)]] keeps it still after Up, until Down starts it again. Tell them so
on the screen: nothing else shows that Down is expected.

For another layout, extend it and place the content yourself, from its top at 0:

[[example:PauseMenu#times]]

- [[api:RollingScreen#newText|newText()]] gives a text in the look of the screen, which unloads it.
- `place(top, height, drawing)` takes anything else, an image for instance: the drawing receives the place of its top on
  the screen. Create the image in `launch()`, before `super.launch()`, and unload it in `unload()`.
- What is out of the screen is not drawn, so a long history costs no more than a short one to draw.
- Override [[api:RollingScreen#onEnd|onEnd()]] to do something else than closing at the end: go to the title scene.

## Its resources

Override [[api:Screen#getInvolvedBatch|getInvolvedBatch()]] to name the batches the screen needs. They are held from its
opening to its closing, and the scene may hold the same ones. While they load, the screen has the inputs and pauses the
game, but nothing of it is drawn; going back closes it. It waits for its own batches only, whatever the scene is loading
at that moment. A pause should open at once: keep its images in a batch of the scene.

## Its sounds

Every screen, those of the engine too, takes three sounds by their names, before it opens or in `launch()`:

- [[api:Screen#setMoveSound|setMoveSound]]: the player selects another element;
- [[api:Screen#setValidateSound|setValidateSound]]: they validate one, even if it closes the screen;
- [[api:Screen#setBackSound|setBackSound]]: they go back with Escape or the east button.

There is none by default. Load them in a batch of the scene, or of the screen: a sound that is not loaded is reported in
the log and the screen stays silent.

## Veil and slide

[[api:Screen#setVeil(Color4f, float)|setVeil]] draws a color between the screen and what is below, fading in and out
over a number of seconds. [[api:Screen#setSlide|setSlide]] makes the screen come from an edge and go back to it. Both
follow the real time and are only drawn: the inputs and the pause change at once, so a player in a hurry never waits for
an animation.

## Screens a mod can replace

Register a screen under an identifier in your plugin:

[[example:PauseMenu#register]]

Open it with `screens().open(OPTIONS)`, or make it the pause with
[[api:ScreenStack#setPauseScreen(Identifier)|setPauseScreen(identifier)]]. A plugin that comes later puts its own in its
place, without touching your scenes:

[[example:PauseMenu#replace]]

In the console, `screen` lists what is open, with the title and the message of a `MenuScreen`; `screen open bag` and
`screen close` drive the stack; write the whole identifier, `adventure:options`, when the engine or a mod has a screen of
the same name. A test reads them with [[api:MenuScreen#title|title()]] and
[[api:MenuScreen#message|message()]].

## See also

- [Options of the player](player-options.md#the-screen-of-the-options): the screen of the options, ready to open from a
  pause, and the one that asks to keep a change of the display.
- [Text menus](text-menus.md): the column of entries of a `MenuScreen`, on its own in a scene.
- [Menus with a gamepad](gui-navigation.md): sliders, check boxes and choices for the group of a screen.
- [The time of the game](game-time.md): what stops in a pause, and what goes on.
