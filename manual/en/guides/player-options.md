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
| `choice` of a list of texts | one of them; a `Supplier` gives a list known only on this machine, such as its screens | the text |
| [[api:io.github.mightycode.mightylib.options.Option#of|of]] | a type of yours, an [[api:OptionType]] | what your type writes |

`label`, `description` and `page` are for the screen where the player sets it. They give a new option each, so keep
the last one in your constant.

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

## The screen of the options

The engine has the widgets, your game has the look. A widget shows an option and changes it, and keeps nothing itself:

[[example:PlayerOptions#screen]]

[[api:EngineOptions#version|version]] moves with any value: the page then shows them all again, whoever changed them.
[[api:EngineOptions#registered|registered]] gives the option as the plugins left it, so the slider has the right
bounds even if a mod changed them. To build a page from what is registered, go through
[[api:EngineOptions#pages|pages]] and [[api:EngineOptions#page|page]].

Open it from your pause, as any [screen](screens.md).

## The options of the engine

They are registered in every game, with their effect: put the ones you want in your screen.

| Option | Default | What it does |
|---|---|---|
| [[api:EngineOptionKeys#MASTER_VOLUME|MASTER_VOLUME]] | 1 | the volume of everything |
| [[api:EngineOptionKeys#MUTED_WITHOUT_FOCUS|MUTED_WITHOUT_FOCUS]] | no | no sound while the player uses another program |
| [[api:EngineOptionKeys#PAN_STRENGTH|PAN_STRENGTH]] | 0.8 | how far to the left and to the right the sounds go; 0 for a player who hears with one ear |
| [[api:EngineOptionKeys#RUMBLE|RUMBLE]] | 1 | the strength of the [rumble](gamepads.md#the-setting-of-the-player) |
| [[api:EngineOptionKeys#GAMMA|GAMMA]], [[api:EngineOptionKeys#BRIGHTNESS|BRIGHTNESS]], [[api:EngineOptionKeys#CONTRAST|CONTRAST]] | 1 | the picture, on this machine |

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
it. A file that is not JSON is copied beside as
`.invalid` before the next change replaces it.

An option that changes its identifier loses the value of the players: choose the name with care.

## See and test

| Command | Effect |
|---|---|
| `option list` | every option and its value; `option list cards` those of one plugin |
| `option get cards:speed`, `option set cards:speed 1.5` | reads one, changes one, as the player would |
| `option reset cards:speed`, `option reset --all` | gives the default back |

Two engines on the same folder are two runs of the game:

[[example:PlayerOptionsTest#test]]

## See also

- [Screens over a scene](screens.md): open the options from the pause.
- [Sounds](sounds.md): the volume of the player and the gain of the game.
- [Tweak values in game](tweak-values.md): the values you tune, not the player.
- [Demo scenes](../reference/demo-scenes.md): `SaveSlots2D`, an option of each type.
