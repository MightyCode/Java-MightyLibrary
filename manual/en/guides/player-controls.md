# Keys and buttons of the player

A player with another keyboard, a single hand or other habits wants other keys. You say which actions they may change,
and the engine does the rest: a page in the [screen of the options](player-options.md#the-screen-of-the-options), by the
keyboard, a gamepad or the mouse, the choices kept for the next runs, and the help texts of your game that follow.

## Open an action to the player

[[example:PlayerControls#register]]

[[api:InputsSection#remappable(InputAction,String)|remappable]] gives the action its name in the page "Controls". An
action you do not open keeps its inputs, and the screen does not show it: a mod does not make your game show actions you
kept for yourself. Give another page as the third argument to split a long list.

The bindings stay the defaults: change them in your next version, and the players who never touched the action get the
new ones.

## What two actions may share

The horn and the rope both start with E, and nobody minds: one is used in the jeep, the other on foot. Say so, or the
player is told that E is already taken:

[[example:PlayerControls#declare]]

[[example:PlayerControls#rules]]

- An [[api:ActionSet]] holds the actions used at the same time. Two actions compete for a key only when they share a
  set, or when one of them is in none: without any set, every action competes with every other.
- [[api:InputsSection#onConflict(EConflictRule,InputAction,InputAction...)|onConflict]] says what happens to an action
  whose key is taken. By default both exchange their keys ([[api:EConflictRule#SWAP|SWAP]]), so no action is left
  without any. [[api:EConflictRule#SHARE|SHARE]] keeps it for both, [[api:EConflictRule#REFUSE|REFUSE]] refuses the
  choice.
- [[api:InputsSection#impose|impose]] keeps an input for ever, beside the ones the player changes: the page shows it, and
  no other action takes it. Use it for what must always work.
- [[api:InputsSection#forbid(IAction,IAction...)|forbid]] keeps an input out of reach of every action, or of a single one
  when you name it first. The Windows keys and the guide button of the gamepads are forbidden already, since the system
  takes them.

Two players on two gamepads can each have their own buttons: see
[Several players on one screen](local-multiplayer.md#buttons-of-their-own).

An action always keeps one input at least by device where it had some: the last one cannot be cleared.

## The page

It is part of [[api:OptionsScreen]]: nothing to write. Open it directly from your pause:

[[example:PlayerControls#pause]]

The page shows one device at a time, the one the player used last. Each action has a cell by input: a validated cell
waits for the next one, taken as soon as it is pressed, and [[api:MenuActions#CLEAR]] (Delete, Backspace or the west
button of a gamepad) empties it. Escape or Start gives up, as five seconds without anything. A line under the list says
what the choice did, to the other action too. "Defaults" gives back the inputs of the page.

A combination such as Ctrl+S is shown and may be a default, but the player replaces it by a single input.

### Under headings

[[example:PlayerControls#headings]]

The actions of a heading come together, in the place of the first one, after those that have none. Any option has the
same with [[api:io.github.mightycode.mightylib.options.Option#heading(String)|Option.heading]].

### Its texts and its cells

[[example:PlayerControls#look]]

[[api:InputsSection#slots|slots]] is the number of cells an action shows, two by default; an action with more inputs shows
them all. The rest is said to the [[api:ControlsBlock]], which draws the actions in the page: every text has its setter,
and [[api:ControlsBlock#setupPicker|setupPicker]] changes the delay and the action that gives up. The look is that of the
[screen](player-options.md#its-texts-its-sounds-and-its-look).

## Show the right key

Never write a key in your texts: ask for the one the player chose, on the device they hold.

[[example:PlayerControls#help]]

[[api:IInputs#text(InputAction)|text]] names the first input of the action for the layout of the keyboard and the model of
the gamepad. [[api:IInputs#texts(InputAction)|texts]] gives them all, and both take a device as a second argument. Keep
the text until [[api:IInputs#textsVersion|textsVersion]] changes: another device used, or another choice.

## A screen of your own

[[api:Controls]], given by `engine().controls()`, holds the inputs and the rules, and an [[api:InputPicker]] waits for the
next one. This screen asks for the key of the jump alone:

[[example:PlayerControls#picker]]

While it waits, nothing else reads the inputs: neither your scene, nor the menu under it, nor the console. The key that
was taken reads released until the player lets go, so Enter can become the jump without validating anything.

[[api:Controls#choose|choose]] follows the same rules as the page and changes nothing when it refuses. The
[[api:ControlChange]] it gives says what was done, to which other actions, and as a sentence with
[[api:ControlChange#message|message]]. [[api:Controls#check|check]] says it without changing anything.

For a list of actions in a layout of yours, ask [[api:OptionWidgetLook#blocks|OptionWidgetLook.blocks]] for the lines of the
engine: see [a page written by hand](player-options.md#a-page-written-by-hand).

## See and test

| Command | Effect |
|---|---|
| `input bindings` | the inputs of every action |
| `input bind climber:jump keyboard_mouse 1 key:X` | gives an input, as the player would |
| `input unbind climber:jump keyboard_mouse 1` | clears one |
| `input reset climber:jump`, `input reset` | gives the defaults back |
| `input conflicts` | the inputs shared by actions that should not: check your defaults with it |

Two engines on the same folder are two runs of the game:

[[example:PlayerControlsTest#test]]

## See also

- [Options of the player](player-options.md): the screen that holds the page, and where the choices are kept.
- [Gamepads](gamepads.md): the names of the buttons by model of gamepad.
- [Several players on one screen](local-multiplayer.md): each half of the keyboard has its own inputs in the page,
  and each gamepad if you ask for it.
- [Demo scenes](../reference/demo-scenes.md): `Inputs2D` opens the page, `Greenhouse2D` has a page for its own actions, in a
  screen of its own, and writes the inputs of the moment beside its grid.
