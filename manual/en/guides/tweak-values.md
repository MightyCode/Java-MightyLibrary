# Tweak values in game

A game is full of fixed values: a run speed, a jump height, a gravity, a duration, a color. Finding the right one
means trying many. Declare such a value as a *tweakable value* and you change it while the game runs, with the command
`tweak`, without compiling again; the values you settle on are written to a file that tells you which line of your
code to change.

## Declare and read a value

[[example:Runner#runner]]

[[api:Tweaks#floatValue|Tweaks.floatValue]] declares the value once for the whole program, as a `static final`
field: its identifier (`namespace:path`, in the namespace of your game, lowercase), its default and, optionally,
bounds ([[api:FloatTweak#range|range]]), a step for a slider and a description. Read it with `get()` where it is
used, at each use: a copy taken at the start would never see a change. `get()` allocates nothing, so it can be read at
every frame.

Seven types exist: [[api:BoolTweak]], [[api:IntTweak]], [[api:FloatTweak]], [[api:EnumTweak]],
[[api:Vector2Tweak]], [[api:ColorTweak]] and [[api:StringTweak]]. The vector and the color are written into an
object you give (`get(out)`), again without allocation. An identifier is declared once: a second declaration throws,
so two parts of the game never share a value by mistake.

## Change it while the game runs

In debug mode, open the console and use the command `tweak` (developer level, absent from a released game):

| Command | Effect |
|---|---|
| `tweak list [filter] [--changed]` | the entries: values, monitors and buttons, with their line of declaration |
| `tweak tree [node] [--search text] [--depth n]` | the entries as a tree (see below) |
| `tweak get <id>` | one value or monitor with its description |
| `tweak set <id> <value>` | changes a value: `true`, `12`, `13.5`, a constant of the enum, `x y`, `r g b [a]` or `#rrggbb`, a text |
| `tweak reset <id or node>` or `tweak reset --all` | gives back the default of the code, of one value or of every value under a node |
| `tweak press <id>` | runs the action of a button |
| `tweak changes` | the file of the values changed |
| `tweak window` | a window to change them with the mouse |

A value out of its bounds is refused with the reason. Tab completes the identifiers, the nodes, `true` and `false` and
the constants of an enum. To rebuild something when a value changes (a texture of a new size), add a listener with
[[api:Tweak#onChange|onChange]]: it runs after each change, on the main thread of the engine that added it.

## Each engine keeps its own value

A value changed belongs to the engine that changed it: the engine of the current thread reads its own value, and
code that runs without engine reads the default. This is why a test of your game can change a value without
disturbing the others, and why each test starts from the values of the code:

[[example:RunnerTest#test]]

## Keep the values you found

In debug mode, each value that differs from the default is written to `tweaks.txt`, in the folder of the player's
data (`data/` by default):

```text
manual:runner.speed = 13.5   # default 15, Runner.java:12 (io.github.mightycode.mightylibmanual.Runner)
```

The default stays in your code, which remains the truth: report the value at the line given, and the line leaves the
file at the next start. Until then, the next start in debug mode reads the file back and applies its values (a line
in the log lists them), so you keep tuning where you stopped. A line that cannot be read, or whose value is refused,
stays in the file with a warning. A released game neither reads nor writes this file; `set` from the code still
works there, as an ordinary value.

## Values of one object

An object alive (a moving platform, a world, a camera) declares its values in a group, created on the main thread,
named after it: [[api:Tweaks#group|Tweaks.group("platform")]] gives the group `platform`, then `platform#2` for a
second platform alive. Its values (`platform.speed`) are those of the object, listed by the command while the object
lives; close the group with [[api:TweakGroup#close|close()]] when the object ends (in the `unload` of its scene).
When a setter of the object gives the value, it calls `setDefault`: the value given by your code becomes the default,
and `tweaks.txt` cites the line that calls the setter. The engine does this for the gravity of an arcade world
(`world.gravity`, set by `setGravity`) and for the speeds of the camera moved by the keys (`camera.move_speed`).

An object rebuilt while the game runs (a level loaded again, a file of data edited) keeps the values you tuned with
[[api:TweakGroup#replace|replace()]]: it closes the group and gives the one that takes its place, with the same name,
where each value you changed by hand stays when its name and its type do. A group declared from a data file names
its place with [[api:TweakGroup#declaringAt|declaringAt("file:line")]], shown in place of the line of Java. A
[[api:StringTweak]] limited to a few words takes them with [[api:StringTweak#oneOf|oneOf(...)]]. The tweaks of a Lua
script work this way (the page [Entity scripts](entity-scripts.md) shows them).

## Watch the state and run actions

A group also holds what is not a setting: a *monitor* shows a state of the object (a position, a count, a flag) and a
*button* runs an action of the debug tools (restart, reload the level, freeze):

[[example:MovingPlatform#platform]]

[[api:TweakGroup#watchFloat|watchFloat]], `watchInt`, `watchBool`, `watchVector2`, `watchColor` and `watchText` take
a function or an object read in place. A monitor is read only while a tool shows it, on the main thread of the engine:
the game pays nothing otherwise. It is never written and never saved; a function that throws shows `error: ...` with
one error in the log. [[api:TweakGroup#button|button]] gives a [[api:TweakButton]]: its action runs on the main thread
of the engine, in the scene that declared it, and an exception is reported without stopping the game. A test reads
and presses them through the command:

[[example:MovingPlatformTest#test]]

## The tree of the entries

The tools show the entries as a tree deduced from their identifiers, without any category to declare:

- **Settings** holds the global values, by namespace then by each part of the path: `demo:physics.gravity` is under
  `demo` > `physics`. This is the setting of a type, shared by all its objects (`enemy.max_speed` of every enemy).
- **Objects** holds the groups, by each part of their name: name a group `entities.player` or `entities.enemy` and
  the objects are gathered under `entities`. This is the setting of one instance (`entities.enemy#3.speed`).

A node is a prefix of the identifiers of its entries. `tweak tree entities --depth 1` shows a node and its children,
with the number of values changed under each one; `tweak reset entities.enemy#3` gives back the defaults of every value
under that node.

## The window and the web page

`tweak window` opens a window of its own, kept when the scene changes, in two zones. On the left, the hierarchy:
the nodes, folded or unfolded, with the number of values changed. On the right, the inspector of the node chosen: its
entries, then a section by child node that you can fold, each with a `reset`. A value shows its control under its name
(a checkbox, a slider that stops on its step, arrows for an enum, fields for the others: Enter applies them), its
description and the line of its declaration; a value changed is shown in orange with a `reset` button. Monitors are
read a few times per second, buttons are pressed with the mouse. A zone with more lines than it can show has a scroll
bar: turn the wheel or drag the bar. The search field at the top keeps the entries whose identifier or description
holds the text. The node chosen, the folds, the search and the width of the two zones are found again at the next
start (debug mode).

The same view exists in a browser of your computer, handy on a second screen or to keep the game window free. Type
`web` in the console: it starts the HTTP debug server of the engine and gives its address with a secret token.

```text
> web
HTTP debug server started: http://127.0.0.1:7780/?token=42f6...
  tweaks: http://127.0.0.1:7780/tweaks/?token=42f6...
```

Open the address of `tweaks`: a change made in the game or in the console is shown at once in the page, and the page
changes the game through the same commands. The server listens to this computer only, refuses any request without the
token, never runs in a released game, and stops with the engine or with `web stop`. Its first port is set by
[[api:EngineConfig#setDebugHttpPort|setDebugHttpPort]] (the next free one is taken, `-1` disables it). A game or a mod
adds a page of its own by placing `web/<name>/index.html` in its resources: `web pages` lists them.

## See also


- [The debug console](../getting-started/debug-console.md): open the console and type commands.
- [Test your game](../getting-started/test-your-game.md): the test kit and `TestEngine`.
- [Reference of the commands](../reference/commands.md): the command `tweak` in full.
