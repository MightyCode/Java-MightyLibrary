# Text menus

A title screen, a pause menu: a column of texts, one of them selected, chosen with the keys, a gamepad or the mouse. A
[[api:TextMenu]] is that column. You give it its entries and what each one does; it moves the selection, runs the
action and plays its sounds.

[[example:TextMenuExample#menu]]

One entry is always selected, written `> Play <`: a player who opens the menu with a gamepad sees at once where they
are, and the mouse leaving the menu does not lose the selection. The scene updates the menu once a tick, draws it and
unloads it:

[[example:TextMenuExample#tick]]

The menu reads the real time, so it works in a [pause of the game](game-time.md#pause). To open one over the game,
with its pause and its keys, a [screen](screens.md) does the rest.

## The actions

A menu given no action reads the [[api:MenuActions]] of the engine: the arrows, the cross and the left stick of a
gamepad to move, Enter, Space and the south button to validate, the left click. To follow the keys of your game
instead, give it your own actions, declared by your plugin:

[[example:TextMenuExample#actions]]

[[api:TextMenu#setupActions|setupActions]] takes the two moves, then what validates the selected entry wherever the
mouse is. The clicks are given apart, to [[api:TextMenu#setClickActions|setClickActions]]: a click counts only on the
row under the mouse, so a click beside the menu does nothing. Up and Down held repeat, at the pace of
[[api:TextMenu#setKeyRepeat|setKeyRepeat]], and stop at the end of the menu; pressed again there, they go to the other
end unless [[api:TextMenu#setLooping|setLooping(false)]].

The action of an entry runs at the very end of [[api:TextMenu#update()|update()]]: it can launch another scene or
unload the menu. An entry added without action is read with [[api:TextMenu#activated|activated()]], the entry
validated at this tick or `null`.

## Disable, hide, rename

[[api:TextMenu#add(String)|add]] returns the [[api:TextMenuEntry]], to keep when it changes:

- [[api:TextMenuEntry#setEnabled|setEnabled(false)]] fades it and the selection skips it: *Continue* without a game to
  continue.
- [[api:TextMenuEntry#setVisible|setVisible(false)]] takes it out of the column, without a hole: *Restart the room*
  where there is no room.
- [[api:TextMenuEntry#setLabel|setLabel]] changes its text.

All of them work at any time, from the action of another entry too:

[[example:TextMenuExample#change]]

When the selected entry is disabled or hidden, the selection goes to the next one, or to the previous one when it was
the last.

## Change a value with Left and Right

*Level: Easy*, a number of lives: an entry can show a value and change it in place.
[[api:TextMenuEntry#onSide|onSide]] is told `Left` or `Right` while the entry is selected:

[[example:TextMenuExample#side]]

You keep the value and write it in the label:

[[example:TextMenuExample#level]]

A click or a validation still runs the action of the entry: give it the next value, for a player who has only the mouse.
Without `onSide`, Left and Right do nothing.

Left and Right held repeat slower than the moves, to read each value: after half a second, then every 0.3 second, or at
the pace of [[api:TextMenu#setSideKeyRepeat|setSideKeyRepeat]]. They are the [[api:MenuActions]] of the engine, even in
a menu with its own actions: [[api:TextMenu#setSideActions|setSideActions]] gives others. No sound is played, so play
yours in `onSide` if you want one.

In a [[api:MenuScreen]], the entry is reached through
[[api:MenuScreen#setupMenu|setupMenu]]: `screen.setupMenu(menu -> menu.entries().get(0).onSide(...))`, on an entry added
with `addKeepingOpen`. For a page of sliders and choices, see [Menus with a gamepad](gui-navigation.md).

## A picture beside an entry

A star on a level won, a padlock on a locked one: [[api:TextMenuEntry#setIconAfter|setIconAfter]] and
[[api:TextMenuEntry#setIconBefore|setIconBefore]] draw a picture against the text of one entry, at the size you give.

[[example:TextMenuExample#icon]]

The picture is any [[api:IGUIDrawable]]: a texture ([[api:TextureDrawable]]), an SVG drawing ([[api:SVGDrawable]]), a
plain color. The text and its pictures are aligned together, and the selection does not move them. `null` takes the
picture away. The menu does not unload it, because several entries may show the same one: unload it after the menu.

For a picture on every entry, give an icon to the [style](#look) instead.

## Sounds and help texts

[[example:TextMenuExample#sounds]]

The first sound is played when the player moves the selection, not when your code does it with
[[api:TextMenu#select|select]]. The menu does not load them: they are in a batch of the scene, and their volume or
their variants are in [their description](sounds.md).

[[api:TextMenu#onSelectionChanged|onSelectionChanged]] tells you the entry selected each time it changes: a line of help
under the menu, a vibration.

## Open a web page

An entry can lead to the page of your game, its sources or a report form, in the browser of the player:

[[example:TextMenuExample#link]]

[[api:ILinkService#open|links().open]] takes a whole address, `http://` or `https://`. Anything else is refused, because
the system would start a program as readily as a page, and an address may come from a file or a mod. It answers `false`
when nothing was opened, with the reason in the log: show the address instead. The game usually loses the focus, and
nothing is opened under the test kit nor while a [replay](replays.md) is played.

To open the pages elsewhere, in the overlay of a store for example, give your own [[api:ILinkOpener]] to a
[[api:LinkService]] and register it with `registry.services().replace(EngineServices.LINKS, ...)`: the addresses are
still checked before they reach it.

## Place

[[api:TextMenu#setPosition|setPosition]] is the center of the first row, in virtual pixels of the screen, and
[[api:TextMenu#setSpacing|setSpacing]] the distance to the next one. With
[[api:TextMenu#setAlignment|setAlignment]] on the left or on the right, the position is that side of the column.

To set an entry apart, *Quit* under the modes of the game for example, give it a space above it:

[[example:TextMenuExample#space]]

[[api:TextMenuEntry#setSpaceBefore|setSpaceBefore]] is added to the distance between the rows; the space above the
first entry shown is ignored, so the menu stays at its position when you hide the entries before it.

The mouse selects a row anywhere in the width of the column, not only on its letters, so a short label is as easy to
click as a long one. The column is as wide as its widest label with its pictures;
[[api:TextMenu#setRowSize|setRowSize]] gives another size.

## Look

[[example:TextMenuExample#style]]

The entries are drawn by a [[api:ButtonStyle]], as every [[api:Button]]: colors by state, a background, an icon.
[[api:ButtonStyle#setTextDecoration|setTextDecoration]] writes something around the label in a state. On a column
aligned to the left, give `NORMAL` a prefix of the same width as the one of `HOVERED`, or the label moves when it is
selected.

A style you give is yours to unload, after the menu. To change only a color, change the one of the menu instead:
[[api:TextMenu#style|style()]].

## One menu per player

A menu reads the whole window. Given the inputs of one player, it answers to them alone; two players then choose at the
same time, each in their menu:

[[example:TextMenuExample#player]]

There is one mouse, so these menus have none. The players are those of
[Several players on one screen](local-multiplayer.md).

## See also

- [Screens over a scene](screens.md): a pause or a confirmation over the game, opened and closed for you.
- [Menus with a gamepad](gui-navigation.md): sliders, check boxes and choices, buttons in a grid.
- [From the menu to the result](menu-to-result.md): a title menu and a result menu around a game.
- [The time of the game](game-time.md): pause the game under its menu.
- [Sounds](sounds.md): the volume and the variants of the sounds of the menu.
- [SVG buttons](svg-buttons.md): buttons placed freely, drawn from a file.
