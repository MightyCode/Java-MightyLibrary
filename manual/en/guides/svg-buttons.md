# SVG buttons

Draw the buttons of your menus from one SVG file: a group per state (normal, hovered, pressed, disabled), drawn in
nine-slice so that one file makes a small button and a wide one with the same corners. An [[api:SVGDrawable]] is the
background of a [[api:ButtonStyle]]; every [[api:Button]] of the style draws it in its own rectangle.

[[example:SVGButtons#style]]

The SVG files are read by the loader of the plugin of your game, as in [SVG drawings](svg-drawings.md#load-the-files).

## The buttons

[[example:SVGButtons#buttons]]

A [[api:GUIGroup]] keeps one button selected, moved by the mouse, the arrows or a gamepad, and tells which one is
validated at each update ([Menus with a gamepad](gui-navigation.md)):

[[example:SVGButtons#update]]

[[api:Button#setPosition|setPosition]] and [[api:Button#setSize|setSize]] are in virtual pixels of the screen; the
style and its drawing are shared, so a hundred buttons cost one file. Unload the buttons, then their style: it owns the
drawing.

## The states of the file

Draw each state as a group with an id in your editor:

[[example:buttons/svg/menu-button.svg]]

The drawing shows the group of the state of the button and hides the others: `normal`, `hover`, `pressed` and
`disabled` by default ([[api:SVGDrawable#NORMAL_ID|NORMAL_ID]] and its neighbours).
[[api:SVGDrawable#setStateId|setStateId]] gives a state another id, so the files of your artist keep their names;
two states given the same id share their look. A state whose group is missing shows `normal`, faded for `disabled`. A
file without any of these ids is drawn whole in every state: an icon.

## Nine-slice

A button is wider than its file. Drawn stretched, its round corners would be stretched too; in nine-slice, the corners
keep the size of the document, the edges stretch along one side and the center along both.

Draw a hidden rectangle with the id `slice` in the file: its box marks the corners, from the sides of the view box. The
drawing reads it when it loads ([[api:SVGDocument#nineSliceMargins|SVGDocument.nineSliceMargins]] reads the same
margins in code). [[api:SVGDrawable#setSliceId|setSliceId]] reads another rectangle,
[[api:SVGDrawable#setNineSlice|setNineSlice]] gives the margins in units of the view box instead, and a file without
either is scaled as a whole.

A nine-slice is drawn through an image made at the size of the document, so the corners stay crisp at any size of the
button: a drawing is in texture mode by default ([[api:SVGDrawable#setDrawMode|setDrawMode]]). The edges and the center
are stretched, never repeated: keep them plain, or draw the pattern in the corners.

## Icons and colors

- [[api:ButtonStyle#setIcon|setIcon]] adds a second drawing next to the text: an `SVGDrawable` of an icon, sized by
  [[api:ButtonStyle#setIconSize|setIconSize]] and placed by [[api:ButtonStyle#setIconPlace|setIconPlace]].
  [[api:EIconPlace]] puts it at the left or at the right of the text, above it, or alone.
- An icon without nine-slice is scaled as a whole and placed in its rectangle by
  [[api:SVGDrawable#setAlign|setAlign]], centered by default.
- [[api:SVGDrawable#setCurrentColor|setCurrentColor]] colors what the file paints with `currentColor`: one file for
  the buttons of every color of your menus.
- [[api:ButtonStyle#setTextColor|setTextColor]] gives the text a color per state.

## Labels too long

A label wider than its button is written whole, past its sides, until
[[api:ButtonStyle#setTextOverflow|setTextOverflow]] says otherwise: [[api:ETextOverflow#ELLIPSIS|ELLIPSIS]] cuts it and
ends it with "...", [[api:ETextOverflow#WRAP|WRAP]] writes it on several lines, in the height you gave to the button.
It is worth setting for what the player types, such as the name of a save, and for the rows of a list
([[api:ScrollList#setRowStyle|setRowStyle]]). [[api:Button#label|label()]] is always the whole label.

## See also

- [SVG drawings](svg-drawings.md): load the files, vector or texture, the elements and animations of a file.
- [Text menus](text-menus.md): a column of texts, one always selected, placed by the menu.
- [Pixel-perfect display](pixel-perfect-display.md): the virtual pixels of the screen the buttons are placed in.
