# SVG drawings

Draw the icons, badges and pieces of interface you made in Inkscape or Figma as they are, sharp at every size: an
[[api:SVGRenderer]] draws an SVG file of your resources in the world, in vector or through an image. Your game changes
the elements of the file by their id, plays the animations written in the file, and tints it with a color of its own.

[[example:SVGIcons#draw]]

## Load the files

The SVG files are read by an optional loader: add it in the plugin of your game. Each file is named after its file name
without extension, from any folder of your resources.

[[example:SVGIcons#plugin]]

List the files a scene draws in one of its batches, under the type `SVGData`, so they are loaded before its launch:

[[example:icons/batchs/icons.batch]]

A file is read once, on a worker; every renderer of the file shares its tree ([[api:SVGData#document()|document()]])
and its geometry. A renderer of a file that is not loaded yet draws nothing until it is.

## Draw

Without a size, a renderer has the size of the document (its pixels at 96 dpi) divided by the pixels per unit of its
camera: see [SVG drawings in the units of the world](world-units.md#svg-drawings).
[[api:SVGRenderer#setSize|setSize]] gives it a size in units: the view box of the file is stretched onto it as its
`preserveAspectRatio` says, and a negative side mirrors it.

- **Position**: [[api:SVGRenderer#setReferenceDirection|setReferenceDirection]] or
  [[api:SVGRenderer#setReferencePoint|setReferencePoint]] choose the point of the size placed at the position, the top
  left corner by default; it is also the point the renderer turns around.
- **Color of the game**: a file painted with `currentColor` takes the color given by
  [[api:SVGRenderer#setCurrentColor|setCurrentColor]]. One file then makes the red, blue and gold versions of an icon.
- **Opacity**: [[api:SVGRenderer#setOpacity|setOpacity]] fades the whole file.
- **Tint**: [[api:SVGRenderer#setTint|setTint]] multiplies every color of the file, gradients included, whatever it is
  painted with: green for a poisoned enemy. [[api:SpriteComponent#setColor|SpriteComponent.setColor]] sets it for an
  entity.
- **Edges**: smooth by default (a fringe of one pixel); [[api:SVGRenderer#setAntialiasing|setAntialiasing(false)]]
  gives sharp edges.

The geometry is built on the workers at the first draw. [[api:SVGRenderer#prepare()|prepare()]] asks it before the
first draw, and [[api:SVGRenderer#isReady()|isReady()]] says when something is drawn: call it in the launch of a scene
whose first frame must show the drawing.

## Vector or texture

A renderer draws in vector by default: its triangles are sharp at any zoom and follow a change of its elements
without building anything (a trim, dashes moved or a clip path moved aside: see below). [[api:SVGRenderer#setDrawMode|setDrawMode]]([[api:ESVGDrawMode#TEXTURE|TEXTURE]]) draws it through an
image of the file made in a texture instead:

[[example:SVGIcons#texture]]

Choose the texture for many icons that never change: the renderers of the same file at the same size and with the same
values share one image, a quad each. Choose it too for a group with an opacity over shapes that overlap: in vector, the
opacity is multiplied into each shape, so their overlaps show; the image fades the group as a whole. Keep the vector for
what changes at each frame or grows on screen.

- The image follows the size drawn on screen by steps, made again when the zoom crosses one;
  [[api:SVGRenderer#setTextureSize|setTextureSize]] fixes it instead. A file over 4096 pixels on screen, or far larger
  than the view, is drawn in vector: sharp, and only the part seen is built, but the overlaps of a faded group show
  again. Fix the size if that change must not be seen during a zoom.
- Renderers whose elements are changed to the same values share an image too, made again when a value changes.
- A renderer whose file plays its animations, or whose file animates an opacity, gets an image of its own, never
  shared, made again when its pose changes.
- A file whose animations change a shape, a stroke, its dashes or a gradient is drawn in vector: the image would not
  show them. So is a renderer while a trim, a dash offset or a moved clip path is set.
- Until its image is made, a renderer is drawn in vector: the first frame never waits.
- The image can be drawn in nine parts, its corners kept: that is how [SVG buttons](svg-buttons.md) keep their corners
  at any size.

## Elements of the file

Give an id to an element in your editor, and [[api:SVGRenderer#element|element(id)]] returns its handle: what it
changes is for this renderer only, never for the file nor for the other renderers.

[[example:SVGIcons#element]]

A handle ([[api:SVGElementState]]) moves, turns and scales the element around a pivot (the center of its box unless
[[api:SVGElementState#setPivot|setPivot]] says another point, in the units of the file), shows or hides it, changes its
opacity, replaces its fill or stroke color and multiplies its colors by a tint. A handle on a group acts on everything
inside. It keeps its state when the file is reloaded; an id the file does not have gives one warning, and its handle
does nothing.

Two changes act on the strokes only: [[api:SVGElementState#setTrim|setTrim]] draws a part of their length (a line that
draws itself, a gauge), and [[api:SVGElementState#setDashOffset|setDashOffset]] moves their dashes (marching ants).
They build a geometry of the renderer's own: give them to the few renderers that need them.

## Animations of the file

The animations written in the file (SMIL: `<animate>`, `<set>`, `<animateTransform>`, `<animateMotion>`) play by
themselves from the first draw. [[api:SVGRenderer#animation()|animation()]] is their player, one for each renderer:

[[example:SVGIcons#animation]]

- [[api:SVGAnimationPlayer#pause()|pause()]], [[api:SVGAnimationPlayer#play()|play()]],
  [[api:SVGAnimationPlayer#setSpeed|setSpeed]], [[api:SVGAnimationPlayer#seek|seek]] and
  [[api:SVGAnimationPlayer#restart()|restart()]] drive the time of the play; it follows the time of the game, so it
  stops when your game pauses. [[api:SVGAnimationPlayer#setAutoplay|setAutoplay(false)]] keeps the pose of the file
  until [[api:SVGAnimationPlayer#play()|play()]].
- An animation written with `begin="indefinite"` waits for your game:
  [[api:SVGAnimationPlayer#begin|begin(id)]] starts it, [[api:SVGAnimationPlayer#end|end(id)]] ends it.

[[example:SVGIcons#update]]

- [[api:SVGAnimationPlayer#setListener|setListener]] tells you when an animation begins, repeats or ends
  ([[api:ISVGAnimationListener]]), on the main thread. The events move on when the renderer is drawn: a renderer that
  is not drawn (out of the screen, not displayed) tells nothing until it is again.
- The handles of the elements act on top of the animation: an arm turned by the game while the file swings it.

## Export from your editor

The engine reads the SVG that the editors write, and leaves out what it does not draw:

- **Inkscape**: save as *Inkscape SVG* or *Plain SVG*. Each layer is a group with an id (`layer1`…), shown in the
  *Layers and Objects* panel: rename it in the *XML Editor* to reach it by `element(id)`. Convert the texts to paths
  (*Path > Object to Path*).
- **Figma**: export as SVG with *Outline text* checked, and *Include "id" attribute* checked to get the names of your
  layers as ids. The shadows and blurs of Figma are written as filters, which the engine does not draw.
- **Not drawn**: text, filters (shadows, blurs), masks, markers (arrow heads of lines), raster images, patterns (the
  fallback color of the paint is used), a nested `<svg>` and `<switch>`. The rest of the drawing is drawn without them.

When a file has such parts, its loading writes one warning that lists them. In code,
[[api:SVGDocument#problems()|SVGDocument.problems()]] gives the same list, with the number of times each one is met.

## Cost

- **Geometry**: the triangles of a file are built once per level of detail, shared by all its renderers. The level
  depends on the size of the drawing on screen: an icon zoomed in takes a finer level, built on the workers while the
  previous one is still drawn. The levels drawn the longest ago are dropped beyond a budget
  ([[api:EngineConfig#setSVGGeometryBudget|setSVGGeometryBudget]], 64 MiB by default). Zoomed far into a file, only
  the part around the view is built, its curves out of it replaced by straight lines, again when the view moves by
  about its size: the cost follows the view, not the zoom. Beyond the finest level the `float` coordinates of the
  file can hold, that level is drawn larger, its edges still sharp. A `PathRenderer` does the same.
- **Draw**: the renderers of one camera are drawn together, like sprites. A changed element costs when it changes,
  not at each frame: work at each frame comes from an animation playing or an element changed at each frame. A trim,
  dashes moved or a clip path moved build a geometry of the renderer's own, on the main thread, at each change. In
  texture, each change of the pose makes the image again.
- **Texture**: the images take memory up to a budget
  ([[api:EngineConfig#setSVGTextureBudget|setSVGTextureBudget]], 64 MiB by default), and only a number of pixels is
  made per frame ([[api:EngineConfig#setSVGTextureRasterBudget|setSVGTextureRasterBudget]]); the images asked beyond
  wait for the next frame, drawn in vector meanwhile.

## Debug

| Command | Gives |
|---|---|
| `svg gem` | the tree of the file as read: ids, paints, transforms, animations |
| `svg gem --id sparkle` | one element and its content |
| `svg cache` | the geometries built, by file and level |
| `svg atlas` | the images of the renderers in texture mode |

The [commands](../reference/commands.md) page lists their options.

## See also

- [SVG buttons](svg-buttons.md): buttons drawn from the states of one SVG file, in nine-slice.
- [Units of the world](world-units.md): the size of a drawing without `setSize`.
