# Menus with a gamepad

A screen of settings, an inventory, a grid of levels: elements placed freely, that a player goes through with the
arrows, a gamepad or the mouse. A [[api:GUIGroup]] keeps one of them selected and moves the selection; you place the
elements and read what they say.

[[example:GUINavigation#group]]

The scene updates the group once a tick, draws it and unloads it. The group does the same for its elements, but not for
their styles, which can be shared with another screen:

[[example:GUINavigation#update]]

[[api:GUIGroup#activated|activated()]] is the element validated at this tick, or `null`. The group reads the real time,
so it works in a [pause of the game](game-time.md#pause). For a simple column of texts, a [text menu](text-menus.md) is
shorter: it places its rows itself.

## One element is always selected

The first element that can be selected is, from the start: a player with a gamepad sees at once where they are. The
mouse moving over an element selects it too, and leaving it does not lose the selection, so only one element is shown
selected whatever the player holds. There is no separate look for the mouse and for the gamepad: the selected element is
in the state `HOVERED`, for which its style gives a color.

[[example:GUINavigation#style]]

[[api:GUIGroup#select|select]] chooses another one in code, and
[[api:GUIGroup#onSelectionChanged|onSelectionChanged]] tells you each change: a line of help, a vibration.

## Where a direction goes

You declare no order for the directions. The group looks at the places of the elements: Down goes to the nearest one
below, those in the same column first. Crossing a wide row, the selection comes back to the column it left. Down at the
bottom goes back to the top, and Right stops at the side; [[api:GUIGroup#setLooping|setLooping]] changes both. A
direction held repeats, and stops at the end so that the player is not lost.

When the places give another answer than yours, impose the neighbor of one element in one direction:

[[example:GUINavigation#neighbor]]

[[api:GUIGroup#setNeighbor|setNeighbor]] with `null` closes the direction. Tab and Shift+Tab ignore the places: they go
through the elements in the order you added them.

## The elements

- [[api:Button]]: a text, an icon, a background ([SVG buttons](svg-buttons.md)). You read its validation.
- [[api:Slider]]: a number, horizontal or vertical. The two directions along it change its value and never leave it, by
  the step of [[api:Slider#setStep|setStep]].
- [[api:CheckBox]]: on or off, changed by a validation.
- [[api:ValueSelector]]: one value of a list, changed by Left and Right, by its arrows, or by a validation.
- [[api:TextField]]: a validation starts the typing. Enter and Escape end it, Up, Down and Tab end it and move on.
  [[api:TextField#setMaxLength|setMaxLength]] limits what is typed or pasted, for a name. It is placed and sized like
  the others, in a scroll area too.
- [[api:ScrollList]]: Up and Down go through its rows, then leave it by its ends;
  [[api:ScrollList#getActivated|getActivated]] is the row validated.

Each one that holds a value tells `onChange` when the player changes it, never when your code does: a screen can fill
its elements without answering to itself.

[[example:GUINavigation#change]]

[[api:GUI#setEnabled|setEnabled(false)]] fades an element and [[api:GUI#setVisible|setVisible(false)]] hides it; the
selection skips both. When the selected element is the one that goes, the next one is selected, or the previous one
after the last.

## More elements than the screen can show

A [[api:ScrollArea]] of the group shows a part of its elements in a rectangle and scrolls the others:

[[example:GUINavigation#scroll]]

It scrolls by whole lines, those at the same height in the content making one: a line that does not fit whole is not
drawn, so nothing is ever cut. The keyboard and the gamepad go through all the lines; the content follows, with a line
ahead of the selection. The wheel scrolls without changing the selection, and the bar only shows where you are. The other
elements of the group stay where they are, such as the buttons under a list.

[[api:ScrollArea#clear|clear]] empties the area and unloads its elements, for another page. To draw something beside an
element, a label for example, ask [[api:ScrollArea#isShown|isShown]] first.

## The actions

The group reads the [[api:MenuActions]] of the engine, ready without any declaration:

| Action | Keyboard and mouse | Gamepad |
|---|---|---|
| Move | arrows | cross, left stick |
| Validate | Enter, Space | south button |
| Back | Escape | east button |
| Next, previous | Tab, Shift+Tab | |
| Next page, previous page | Page Down, Page Up | shoulder buttons |
| Clear | Delete, Backspace | west button |
| Click | left button | |

[[api:GUIGroup#onBack|onBack]] says what Back does, nothing by default. The two pages are read by a
screen with tabs, not by the group, and [[api:MenuActions#CLEAR|Clear]] by a screen whose elements can be emptied, such as
[the inputs of the player](player-controls.md#the-page). A click validates only the element under the
mouse, so a click beside the elements does nothing.

[[api:GUIGroup#setupActions|setupActions]] replaces them by those of your game, `null` for one you do not want. A group
read by one player takes [[api:GUIGroup#setInputs|setInputs]] and [[api:GUIGroup#setMouse|setMouse(null)]], as
[a text menu](text-menus.md#one-menu-per-player).

A screen under another one should not answer to the same keys: [[api:GUIGroup#setActive|setActive(false)]] makes the
group read nothing and show nothing selected, and it finds its selection again when it is back. The press that opened or
closed a screen does nothing in the group it activates, until it is released.

## An element of your own

An element is a class that extends [[api:GUI]]. Four methods are enough: whether the mouse is over it, its rectangle,
its drawing, and what it unloads. The others are hooks to override when you need them:

- [[api:GUI#navigate|navigate]] receives a direction before it moves the selection; return `true` to keep it.
- [[api:GUI#tick|tick]] is called at each update with a [[api:GUITick]]: whether the mouse is over the element, was
  just clicked on it or is held.
- [[api:GUI#validated|validated]] is called last, when the element is validated.
- [[api:GUI#holdsMouse|holdsMouse]] keeps the mouse for the element during a drag.
- [[api:GUI#interrupted|interrupted]] says to drop that drag: the element was disabled or hidden, or its group stopped.

[[example:GUINavigation#component]]

All the elements of a group are drawn with the same camera, the one of the screen by default, because their places are
compared.

## A label beside an element

The mouse selects an element when it is over it. In a page of settings, the name written beside a slider should select
it too: [[api:GUI#setHoverArea|setHoverArea]] gives the element a second rectangle, usually its whole row. A click there
selects the element and does nothing more: the slider does not jump to a value the player did not point at. Give the area
again each time you move the element; [[api:GUI#removeHoverArea|removeHoverArea]] takes it away.

## Sounds

[[api:GUIGroup#setMoveSound|setMoveSound]] is played when the player moves the selection, and
[[api:GUIGroup#setValidateSound|setValidateSound]] when an element is validated. The group does not load them: they are
in a batch of the scene. In the group of a [screen](screens.md#its-sounds), give them to the screen instead, by their
names.

## See also

- [Screens over a scene](screens.md): a group over the game, which reads no input meanwhile.
- [Options of the player](player-options.md#the-screen-of-the-options): a whole screen of these elements, already written.
- [Text menus](text-menus.md): a column of texts, placed for you.
- [SVG buttons](svg-buttons.md): the drawings of the states of a button.
- [Gamepads](gamepads.md): the buttons and the sticks behind the actions.
- [Several players on one screen](local-multiplayer.md): the inputs of one player.
