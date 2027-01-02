# Options of the player

Volumes, subtitles, difficulty, brightness: what the player sets once and expects to find again. You declare each
option, with its default and its bounds; the engine reads the values before the window opens, applies them, keeps every
change, and gives back the defaults.

An option belongs to the player. A value that *you* tune while you build the game, such as the height of a jump, is a
[tweak](tweak-values.md): it never reaches a release as a setting.

## Declare the options

An [[api:io.github.mightycode.mightylib.options.Option|Option]] is a constant: its identifier, the type of its value, its default.

[[example:PlayerOptions#declare]]

| Factory | Value | Kept as |
|---|---|---|
| [[api:io.github.mightycode.mightylib.options.Option#toggle|toggle]] | yes or no | `true` |
| [[api:io.github.mightycode.mightylib.options.Option#range|range]] | a number between two bounds, by steps (0: no step) | `0.35` |
| [[api:io.github.mightycode.mightylib.options.Option#integer|integer]] | an integer between two bounds | `3` |
| [[api:io.github.mightycode.mightylib.options.Option#choice(String,E)|choice]] of an enum | one of its constants | its name in lower case: `champion` |
| `choice` of a list of texts | one of them; a function gives a list known only on this machine, such as its screens, or one that depends on other options | the text |
| [[api:io.github.mightycode.mightylib.options.Option#of|of]] | a type of yours, an [[api:OptionType]] | what your type writes |

`label`, `description` and `page` are for [the screen where the player sets it](#the-screen-of-the-options). They give a
new option each, so keep the last one in your constant.

Register them in your plugin, with what each one changes:

[[example:PlayerOptions#register]]

The effect runs when the engine starts, before the resources load and before your first scene, then at each change. An
option your game reads when it needs it has no effect to give.

A plugin may also change the options of the plugins before it, those of the engine included:
[[api:OptionsSection#defaultValue|defaultValue]] for another default, [[api:OptionsSection#replace(Option<T>)|replace]]
for other bounds or another text.

## Read and change them

[[example:PlayerOptions#read]]

[[api:EngineOptions#get|get]] costs nothing: read the option where you need it, from any thread, rather than keeping a
copy that a change would leave behind.

[[example:PlayerOptions#change]]

[[api:EngineOptions#set|set]] keeps the value within the bounds and on the nearest step, calls the effect, and writes the
file. A choice that is not in the list is an error. [[api:EngineOptions#reset|reset]],
[[api:EngineOptions#resetPage|resetPage]] and [[api:EngineOptions#resetAll|resetAll]] give the defaults back.

In a Lua script, `options.get("cards:hints")` reads an option: a boolean, a number, or a choice as it is kept
(`"champion"`). A script does not change them.

## A change to confirm

A resolution the screen does not show, an interface too large for its own menu: the player can no longer reach the
option to undo it. Declare such an option with [[api:io.github.mightycode.mightylib.options.Option#toConfirm|toConfirm]]:

[[example:DisplayOptions#declare]]

A change is applied by `set`, but written only once the player confirms it. After 15 seconds without an answer, the
engine undoes it by itself, whether your game shows a question or not; a game closed before that starts again with the
last confirmed value. [[api:EngineOptions#unconfirmed|unconfirmed]] lists what waits,
[[api:EngineOptions#confirm|confirm]] keeps everything, [[api:EngineOptions#revert|revert]] undoes everything, and
[[api:EngineOptions#setConfirmationSeconds|setConfirmationSeconds]] changes the delay.

The [screen of the options](#the-screen-of-the-options) does all this by itself. In a page of yours, do not write such
an option at each step of its widget: a player who goes through ten resolutions would see ten. Keep the choices in an
[[api:OptionDraft]], made by [[api:EngineOptions#draft|draft()]]: it is read and set as the options, without any effect,
until [[api:OptionDraft#apply|apply]] gives them all to the engine at once. Then [[api:ConfirmOptionsScreen]] asks the
question, with the seconds left:

[[example:DisplayOptions#confirm]]

A scene, unlike a page, is still updated under its screens: open the question there only when `screens().isEmpty()`.

"Revert" is selected at first, going back reverts, and the screen closes by itself once nothing waits. Its texts are
yours to give: [[api:ConfirmOptionsScreen#setQuestion|setQuestion]],
[[api:ConfirmOptionsScreen#setCountdown|setCountdown]], [[api:ConfirmOptionsScreen#setKeepLabel|setKeepLabel]],
[[api:ConfirmOptionsScreen#setRevertLabel|setRevertLabel]]. For another layout, write a [screen](screens.md) on the same
methods of `EngineOptions`.

## The screen of the options

[[api:OptionsScreen]] is ready: every option registered, those of the engine and of the mods too, with a tab by page.
It is a [screen](screens.md) named `mightylib:options`. Open it from your pause and from your title:

[[example:OptionsMenu#pause]]

The keyboard, a gamepad or the mouse is enough to use it. Page Up and Page Down, or the shoulder buttons of a gamepad,
change the page from anywhere, and a page that does not fit scrolls. A value changes at once, except that of an option to
confirm: it waits for "Apply", with the others. Who leaves before is asked whether to apply or to discard.
"Defaults" gives back the page shown.

Its texts come from the options. Two more help the player:

[[example:OptionsMenu#declare]]

[[api:io.github.mightycode.mightylib.options.Option#valueText|valueText]] gives the text of a value, and
[[api:io.github.mightycode.mightylib.options.Option#enabledWhen|enabledWhen]] says when the option has an effect. Read
the other options from the values it gives you, not from the engine: they hold what still waits for "Apply".
[[api:io.github.mightycode.mightylib.options.Option#hidden|hidden]] keeps an option out of the screen, and
[[api:OptionsSection#hide|hide]] does it for an option of the engine or of another plugin.

### Its order

The options are shown in the order of their registration: those of the engine, of your game, then of the mods. Say in
your plugin what goes elsewhere:

[[example:OptionsMenu#order]]

[[api:OptionsSection#moveAfter|moveAfter]] and [[api:OptionsSection#moveBefore|moveBefore]] place options beside another
one of the same page, and [[api:OptionsSection#pages|pages]] gives the first pages. Each plugin says only where its own
go, and the rest keeps its order: a mod places its page after your first one with `pages("Game", "Mod")`, without
repeating your list. The order is in the registry, not in the screen, so a page written by hand has it too.

### Under headings

[[api:io.github.mightycode.mightylib.options.Option#heading(String)|heading]] puts an option under a title of its page
(`.page("Game").heading("Help")`). The options of a heading come together, in the place of the first one, after those that
have none.

### The first page

[[api:OptionsScreen#setFirstPage|setFirstPage]] opens the screen on a page: the keys from the pause, the sound from the
title.

### The keys and the buttons

The actions you open to the player are options too, in their own page: see
[Keys and buttons of the player](player-controls.md).

### Its texts, its sounds and its look

Replace the screen by one you set up:

[[example:OptionsMenu#look]]

[[api:OptionsScreen#setMoveSound|setMoveSound]] is one of the three [sounds of a screen](screens.md#its-sounds), given to
the questions it opens too. Every text has its setter ([[api:OptionsScreen#setApplyLabel|setApplyLabel]],
[[api:OptionsScreen#setLeaveQuestion|setLeaveQuestion]]…). The look is the one of the other screens:
[[api:OptionsScreen#setFont|setFont]], [[api:OptionsScreen#setFontSize|setFontSize]],
[[api:OptionsScreen#setTextColor|setTextColor]], [[api:OptionsScreen#setStyle|setStyle]] for the buttons and the widgets,
[[api:OptionsScreen#setSliderStyle|setSliderStyle]] and [[api:OptionsScreen#setCheckBoxes|setCheckBoxes]]. The styles
stay yours to unload. [[api:OptionsScreen#setConfirmScreen|setConfirmScreen]] gives another question after "Apply".

### An option of a type of yours

A type says how a value is written, read and kept within its bounds:

[[example:OptionsMenu#type]]

The screen shows the text of the value, that the player cannot change, until the type has a widget. An
[[api:IOptionWidget]] shows a value and tells the ones the player chooses. It keeps nothing: the screen calls
[[api:IOptionWidget#show|show]] each time an option changes, whoever changed it. A widget that does not write its value,
such as a slider, says so with [[api:IOptionWidget#showsText|showsText]]: the screen writes it beside.

[[example:OptionsMenu#widget]]

Register both in your plugin. Every option of this type then has the widget, those of the mods too:

[[example:OptionsMenu#register]]

[[api:OptionsSection#replaceWidget|replaceWidget]] changes the one of an existing type, such as [[api:ToggleType]], in
the whole screen.

### Several options shown together

A widget shows one option. When all those of a type make a single thing (a list to sort, the inputs of the actions), an
[[api:IOptionBlock]] shows them together, as rows of its own. Register it with the class of the type:
[[api:OptionsSection#block|registry.options().block(...)]], or
[[api:OptionsSection#replaceBlock|replaceBlock]] for the one of another plugin.

Each [[api:IOptionRow]] has one element or more, side by side, its height, and what the player reads under the list. The
screen scrolls the rows, moves the selection between their elements, and unloads them. When there are more or fewer rows,
[[api:IOptionBlock#update|update]] answers `true`: the screen asks for new ones and keeps what was selected, from its
[[api:IOptionRow#key|key]].

### A page written by hand

For another layout, write the screen on the same options. The engine has the widgets and the rules of a choice, your
game has the look:

[[example:PlayerOptions#screen]]

[[api:OptionWidgetLook#widget|widget]] makes the widget of an option from its type, those of the mods too. One whose type
has none shows its value and cannot be changed: [[api:IOptionWidget#isReadOnly|isReadOnly]] says so, and the page keeps
it disabled.

[[api:OptionWidgetLook#blocks|blocks]] gives the [blocks](#several-options-shown-together) of a list of options: add the
elements of their rows to your group, and call their `update` at each tick. An option that is not in the result has a
widget. Without blocks, the page would show the inputs of the actions as texts. While no row is selected, show the
[[api:IOptionBlock#description|description]] of the blocks: a default they could not give back is said there.

[[api:OptionDraft#choose|choose]] does what the player expects of a choice: the value changes at once, or waits in the
draft when the option is to confirm. It answers `false` when the option does not have this very value, because it was
refused or brought to the nearest one allowed: show the values again, since the widget is ahead of them.
[[api:OptionDraft#chooseDefaults|chooseDefaults]] does the same for several options. If the page has options to confirm,
add a button that calls [[api:OptionDraft#apply|apply]], then open the
[question](#a-change-to-confirm), and ask what to do of the draft before leaving.

[[api:EngineOptions#version|version]], of the engine and of the draft, moves with any value: the page then shows them all
again, whoever changed them. [[api:EngineOptions#registered|registered]] gives the option as the plugins left it, so the
slider has the right bounds even if a mod changed them. For all of them, go through [[api:EngineOptions#pages|pages]],
then the options of each [[api:EngineOptions#page|page]]: they come in [their order](#its-order).
[[api:GUI#setHoverArea|setHoverArea]] lets the mouse select a row [from its label](gui-navigation.md#a-label-beside-an-element).
Registered in the place of `mightylib:options`, your screen opens wherever the one of the engine did.

## The options of the engine

They are registered in every game, with their effect, and shown by the screen of the options: hide those your game does
not want.

| Option | Default | What it does |
|---|---|---|
| [[api:EngineOptionKeys#MASTER_VOLUME|MASTER_VOLUME]] | 1 | the volume of everything |
| [[api:EngineOptionKeys#MUTED_WITHOUT_FOCUS|MUTED_WITHOUT_FOCUS]] | no | no sound while the player uses another program |
| [[api:EngineOptionKeys#PAN_STRENGTH|PAN_STRENGTH]] | 0.8 | how far to the left and to the right the sounds go; no effect in mono |
| [[api:EngineOptionKeys#MONO|MONO]] | no | everything the same in both ears, the music too, for a player who hears with one ear |
| [[api:EngineOptionKeys#RUMBLE|RUMBLE]] | 1 | the strength of the [rumble](gamepads.md#the-setting-of-the-player) |
| [[api:EngineOptionKeys#GAMMA|GAMMA]], [[api:EngineOptionKeys#BRIGHTNESS|BRIGHTNESS]], [[api:EngineOptionKeys#CONTRAST|CONTRAST]] | 1 | the picture, on this machine |

### The display

The main window follows five more options, on this machine. Their defaults are the display of your project, and the
window opens directly as the player left it.

| Option | Default | What it does |
|---|---|---|
| [[api:EngineOptionKeys#DISPLAY_MODE|DISPLAY_MODE]] | that of the project | a window, an exclusive fullscreen or a borderless one |
| [[api:EngineOptionKeys#DISPLAY_MONITOR|DISPLAY_MONITOR]] | `auto` | the screen, by its name; `auto` is the one your project selects |
| [[api:EngineOptionKeys#DISPLAY_RESOLUTION|DISPLAY_RESOLUTION]] | `screen` | the resolution in exclusive fullscreen, such as `1920x1080`; `screen` keeps that of the screen |
| [[api:EngineOptionKeys#DISPLAY_REFRESH_RATE|DISPLAY_REFRESH_RATE]] | `screen` | the refresh rate in exclusive fullscreen, such as `144` |
| [[api:EngineOptionKeys#VSYNC|VSYNC]] | that of the project | the images wait for the screen |

All but the vsync wait for a confirmation. The place and the size of the window are found again too, and a window
whose screen is unplugged goes to the primary one.

Alt+Enter switches between a window and the last fullscreen mode of the run (borderless until the player keeps the
other one), without a question: the same keys undo it. It is the action
[[api:EngineActions#TOGGLE_FULLSCREEN|TOGGLE_FULLSCREEN]], whose keys a plugin can replace.

To change the display for good from your code, set the option. `setDisplay` on the window writes nothing, and holds only
until one of these options changes. A game whose display is not up to the player removes them:

[[example:DisplayOptions#remove]]

### The volumes

The volumes of your own sounds (music, voices, steps) are options you declare: see
[Sounds](sounds.md#the-volumes-of-the-player).

## Where the values are

In the folder of the player, a JSON file by plugin, that holds only what differs from the default:

| Scope | File | For |
|---|---|---|
| [[api:EOptionScope#PLAYER|PLAYER]], the default | `options/player/cards.json` | the taste of the player: follows them on another computer if you synchronise the folder |
| [[api:EOptionScope#MACHINE|MACHINE]] | `options/machine/cards.json` | what suits this screen or this computer: never synchronise it |

A default is not written: change it in your next version, and the players who never touched the option get the new one.
A value your game no longer allows is read as the default, with a line in the log. A choice that is absent when the game
starts (a screen unplugged) gives the default for this run, stays in the file, and comes back at the next run that has
it. The values before the last change are kept beside, in a `.bak` file: they are used if the file is damaged, which the
next change puts aside as `.invalid`.

An option that changes its identifier in your next version keeps the value of the players if you give its former name
with [[api:io.github.mightycode.mightylib.options.Option#formerly|formerly]]: `.formerly("cards:speed")`. The value moves
to the new name at the first run. Without it, the players find the default again.

## See and test

| Command | Effect |
|---|---|
| `option list` | every option and its value; `option list cards` those of one plugin |
| `option get cards:speed`, `option set cards:speed 1.5` | reads one, changes one, as the player would |
| `option reset cards:speed`, `option reset --all` | gives the default back |
| `option confirm`, `option revert` | keeps or undoes what waits for a confirmation |

Two engines on the same folder are two runs of the game:

[[example:PlayerOptionsTest#test]]

## See also

- [Screens over a scene](screens.md): open the options from the pause.
- [Achievements](achievements.md): what the player has done, kept the same way.
- [Sounds](sounds.md): the volume of the player and the gain of the game.
- [Tweak values in game](tweak-values.md): the values you tune, not the player.
- [Demo scenes](../reference/demo-scenes.md): `SaveSlots2D`, an option of each type; `Windows2D`, those of the display.
