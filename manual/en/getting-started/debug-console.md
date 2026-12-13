# Use the debug console

On this page you open the console of the engine in your game and type a few commands. The console lets you look
inside the running game (scenes, resources, timings) and act on it, without adding code.

## Turn it on

Your game already has it: `Main.createConfig` sets the `DEBUG` mode.

[[example:Main#console]]

In `DEBUG` mode the console and all the commands of the engine are available. In `RELEASE` mode, the default, there is
no console: players of your game do not get the debug commands. Set `RELEASE`, or remove the line, before you share
your game.

## Open it

Start the game (`mvn exec:java`) and press the key under Escape, left of 1: `` ` `` on a US keyboard, `²` on a French
one. A panel opens at the bottom of the window, over the game. Press the same key again, or Escape, to close it.

While the console is open, it receives the keyboard: the arrows no longer move the square.

## Type commands

Type a command and press Enter. Its answer is written in the panel.

- `help` lists the commands. `help stats` tells how to use the command `stats`.
- `stats` shows the timings of the last second (frames and ticks per second, time of a frame), the OpenGL objects
  alive and the memory.
- `screenshot` saves the next frame as a PNG file, in the folder `data/screenshots/` of the folder the game started
  from.
- `problems` lists the errors and warnings of the engine since the start: none, if your game is right.

Tab completes the name of a command or of an argument; press it twice to see the choices. The up and down arrows go
through the commands you typed, those of your previous sessions too: the console keeps them in the file
`console-history.txt` of the player folder (`data/` by default). `console history` lists the last ones, `console history clear` forgets
them. [[api:EngineConfig#setConsoleHistorySize]] sets how many are kept (1000 by default, 0 for none).

The page [Commands](../reference/commands.md) lists every command of the engine, with its arguments.

Next: [share your game](share-your-game.md).
