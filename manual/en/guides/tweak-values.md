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
| `tweak list [filter] [--changed]` | the values: identifier, value, default, bounds, line of the declaration |
| `tweak get <id>` | one value with its description |
| `tweak set <id> <value>` | changes it: `true`, `12`, `13.5`, a constant of the enum, `x y`, `r g b [a]` or `#rrggbb`, a text |
| `tweak reset <id>` or `tweak reset --all` | gives back the default of the code |
| `tweak changes` | the file of the values changed |
| `tweak window` | a window to change them with the mouse |

A value out of its bounds is refused with the reason. Tab completes the identifiers, `true` and `false` and the
constants of an enum. To rebuild something when a value changes (a texture of a new size), add a listener with
[[api:Tweak#onChange|onChange]]: it runs after each change, on the main thread of the engine that added it.

`tweak window` opens a window of its own, kept when the scene changes: a filter at the top (a part of the identifier
or of the description), then one row by value, its control under its name: a checkbox for a boolean, a slider for a
number with bounds (it stops on the step), arrows for an enum, fields for the others (Enter applies them). A value
changed is shown in orange with a `reset` button; the line at the bottom gives the result of the last change, or why it
was refused.

## Each engine keeps its own value

A value changed belongs to the engine that changed it: the engine of the current thread reads its own value, and
code that runs without engine reads the default. This is why a test of your game can change a value without
disturbing the others, and why each test starts from the values of the code:

[[example:RunnerTest#test]]

## Keep the values you found

In debug mode, each value that differs from the default is written to `tweaks.txt`, in the folder of the player's
data (`data/` by default):

```text
manual:runner.speed = 13.5   # default 15 · Runner.java:12 (io.github.mightycode.mightylibmanual.Runner)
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

## See also

- [The debug console](../getting-started/debug-console.md): open the console and type commands.
- [Test your game](../getting-started/test-your-game.md): the test kit and `TestEngine`.
- [Reference of the commands](../reference/commands.md): the command `tweak` in full.
