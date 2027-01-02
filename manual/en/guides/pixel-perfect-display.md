# Pixel-perfect display

A pixel art game is drawn in a small picture, 480 x 270 pixels for instance, then scaled to the window. Scaled by
2.37, some pixels of the picture become 2 pixels of the screen and others 3: lines wobble and sprites shimmer as they
move. The engine scales the picture by a whole factor, counts the world in tiles, and rounds the view of the camera to
the pixel, so that every pixel of your art is a square of the same size, at the same place, at every frame.

## The settings of the game

[[example:Platformer#display]]

- [[api:EngineConfig#setVirtualSize|setVirtualSize]] gives the size of the picture your game draws, in *virtual
  pixels*, whatever the size of the window.
- [[api:EngineConfig#setScaleMode|setScaleMode]] with [[api:EScaleMode#INTEGER|INTEGER]] scales it by the largest
  whole factor that fits in the window: in a window of 1920 x 1080, a picture of 480 x 270 is drawn 4 times larger.
- [[api:EngineConfig#setPixelsPerUnit|setPixelsPerUnit]] makes a unit of the world a tile of 16 pixels: positions,
  sizes and speeds count in tiles (see below).

These are the settings of the main window; another window takes its own with
[[api:WindowConfig#setScaleMode|WindowConfig.setScaleMode]] (`null`: the one of the project) and
[[api:WindowConfig#setVirtualSize|setVirtualSize]].

## Whole factor or fit

| Mode | Factor | Around the picture |
|---|---|---|
| [[api:EScaleMode#INTEGER|INTEGER]] | the largest whole factor that fits | bands of the border color, the picture centered |
| [[api:EScaleMode#FIT|FIT]] (default) | the largest factor that fits, not whole | bands on two sides only |

When the window is smaller than the picture, `INTEGER` falls back to `FIT`: a picture is never cut. The bands are
cleared with the border color, black by default ([[api:WindowConfig#setBorderColor|setBorderColor]]). In
`INTEGER`, the picture is drawn without filtering (each virtual pixel a sharp square); in `FIT`, it is filtered, so
that a pixel stretched by 2.37 stays smooth.

The mode can change while the game runs, from an option screen for example:
[[api:WindowContext#setScaleMode|context().setScaleMode(EScaleMode.FIT)]], applied at the next frame.

## Units and pixels per unit

With 16 pixels per unit, a [[api:Camera2D]] at zoom 1 shows 480 / 16 = 30 tiles across and 270 / 16 = 16.875 tiles
down; the zoom of the player stays apart. Each `camera2D()` of a scene starts with the value of the project, or takes its
own with [[api:Camera2D#setPixelsPerUnit|setPixelsPerUnit]]. The [arcade physics](arcade-physics.md) world takes the
same value: a body, the camera and the images count in the same tiles.

A size given in pixels of an image stays in pixels: `setSizePix(16, 16)` on a renderer of a camera at 16 pixels per
unit draws a tile, one pixel of the image on one virtual pixel at zoom 1. The size of a text and of an SVG drawing is
converted the same way; an image can declare its own pixels per unit (see [Units of the world](world-units.md)).

The mouse comes in units too: `camera2D().transformPosition(mouse.pos())` gives the point of the world under the
cursor, a tile column is `Math.floor` of its x. On the bands, outside the picture, the position goes past the edges
of the view.

## The view rounded to the pixel

A camera that moves by 0.3 pixel would move every sprite by 0.3 pixel: drawn between two pixels, they shimmer. In
`INTEGER`, the camera rounds the view it writes to the nearest virtual pixel; the position you give it is kept as is,
so a slow camera still moves, a pixel at a time. This is [[api:EPixelSnap#AUTO|EPixelSnap.AUTO]], the default:
rounded when the window of the camera is in `INTEGER`, not in `FIT`. [[api:Camera2D#setPixelSnap|setPixelSnap]]
forces it ([[api:EPixelSnap#ON|ON]]) or turns it off ([[api:EPixelSnap#OFF|OFF]]). The rotation is never rounded.

Keep `AUTO` while the game is played. Turn the rounding off when a slow, smooth movement matters more than sharp
pixels: a pan over a large background on the title screen or in a cutscene, a zoom that grows little by little, art
that is not pixel art. The world is then drawn between two pixels, as it moves; give `AUTO` back for the game:

[[example:PlatformerCameraTest#snap]]

Draw your bodies at their pixel too: the [arcade physics](arcade-physics.md) gives each body a whole position in
pixels (`pixelX()`, `pixelY()`), and the [follow camera](follow-camera.md) rounds its own movement so that a body on
whole pixels never trembles on the screen.

## Scrolling by screen pixels

At a factor of 5, a view rounded to the virtual pixel moves by 5 pixels of the screen at a time: a run at 9.5 tiles per
second advances by 2, then 3 virtual pixels at each tick, and the eye sees the steps. One line makes the scrolling as fine as the
window, for the view, the parallax layers and the sprites, while your art keeps its large square pixels:

[[example:PlatformerCameraTest#fine]]

[[api:EngineConfig#setSurfaceResolution|setSurfaceResolution]] with [[api:ESurfaceResolution#WINDOW|WINDOW]] draws the
game on a surface of the size of the picture in the window. Your code does not change: sizes, positions, the camera, the
mouse and the scissor stay in virtual pixels and in units. The default is
[[api:ESurfaceResolution#VIRTUAL|VIRTUAL]], the steps of a whole virtual pixel, a look some games want. Another window
takes its own with [[api:WindowConfig#setSurfaceResolution|WindowConfig.setSurfaceResolution]], and the player can choose
it while the game runs: [[api:WindowContext#setSurfaceResolution|context().setSurfaceResolution(...)]]. It has no effect
without a whole factor: in `FIT`, or in a window smaller than the picture.

- **What becomes finer**: everything that is not a square pixel of an image. A sprite turned or drawn at a zoom of 1.5,
  a smooth shape, an SVG drawing and a smooth font are drawn with the pixels of the window.
- **What keeps its width**: a stroke in [[api:EStrokeUnit#VIRTUAL_PIXELS|VIRTUAL_PIXELS]] (the lines of a
  [[api:GridRenderer]] for instance) and a `non-scaling-stroke` of an SVG file. Two virtual pixels wide, it stays as wide
  on the screen, its dashes as long; only its edges get finer.
- **What keeps its large pixels**: the [2D light](lighting-2d.md), its shadows and its glow in the air. They move with
  the world by a pixel of the window, at almost the same cost as on the small picture.
- **What keeps its size**: the [full screen effects](screen-effects.md). A blur, a shake and a glow go as far as on the
  small picture, the effects of your game too. The halo of a glow is smooth, without large pixels, and follows its light
  by a pixel of the window.
- **Your images**: declare the pixel art with `"qualityType": "pixelart"` in `textures.json`. A filtered image, hidden in
  the small picture, looks blurred on a fine surface.
- **Your own rounding**: a game that rounds a position to the virtual pixel by itself keeps its large steps. Round with
  [[api:Camera2D#snapToPixel|Camera2D.snapToPixel]] instead, on the grid the view is on; its step is 1 /
  [[api:Camera2D#getSurfacePixelsPerUnitX|getSurfacePixelsPerUnitX()]].

### Let the player choose

Some players want the smooth scrolling, others the steps of the old consoles, and a small graphics card may prefer the
small picture. Make it an [option](player-options.md), whose effect changes the surface of the window:

[[example:SmoothScrolling#option]]

The option appears on the page of the display, next to those of the engine, and changes the game behind the menu at
once. The engine has no such option by itself: the steps are a choice of style, yours first.

### What it costs

The card fills the pixels of the window instead of those of the small picture: 25 times more at a factor of 5. The
pixel art costs little for each of them, the light keeps its small picture, the full screen effects grow the most. A
whole game (three backgrounds, lights, shadows, a glow on the full screen), on a large card, a GeForce RTX 4080 SUPER,
and on a small one, the graphics chip inside a Ryzen 7 7800X3D processor:

| Window | Large card, `VIRTUAL` | Large card, `WINDOW` | Small card, `VIRTUAL` | Small card, `WINDOW` |
|---|---|---|---|---|
| 960 x 540 (factor 2) | 0.13 ms | 0.16 ms | 1.1 ms | 2.5 ms |
| 1920 x 1080 (factor 4) | 0.15 ms | 0.32 ms | 2.1 ms | 11.3 ms |
| 2400 x 1350 (factor 5) | 0.18 ms | 0.48 ms | 3.0 ms | 18.0 ms |

A frame at 60 images per second has 16.7 ms: the small card keeps them at a factor of 4, no longer at 5, where the
full screen effects alone take 7 ms. This is why the player should have the choice. Measure your game on the smallest
card you aim at, with `stats frameGpuMs`, the time of the card for a frame. A card with little to do slows down, and
its milliseconds grow: compare the two surfaces in the same run.

The scene `Submarine2D` of the [demo](../reference/demo-scenes.md) is this game: its pause has the option.

## Texts

The engine brings a pixel art font, [[api:EngineResources#PIXEL_FONT]], drawn without smoothing at 16 pixels: give your
texts a font size of 16 or a whole multiple (32, 48), at a whole position, and each of its pixels stays a square.
[[api:EngineResources#PIXEL_FONT_BOLD]], [[api:EngineResources#PIXEL_FONT_ITALIC]] and
[[api:EngineResources#PIXEL_FONT_BOLD_ITALIC]] are its other styles.

By default a game loads all its resources at the start, and the four styles are ready like the rest. Only a game that
loads its resources by batches ([[api:Resources.BatchResourcesMethod]]) has something to do: the engine loads the regular
style alone, and a batch of the game names the texture and the font of each other style it uses.

## Check it in the game

In debug mode, the console gives what the engine computed:

| Command | Gives |
|---|---|
| `?window` | `scaleMode`, `scaleFactor`, `integerScaled` (false when `INTEGER` fell back to `FIT`), `imageRect`, `surfaceScale` (pixels of the surface per virtual pixel) |
| `window scale fit` or `window scale integer` | changes the mode of the window, at the next frame |
| `window surface window` or `window surface virtual` | changes the surface of the window, at the next frame |
| `window border #202020` | the color of the bands |
| `?camera main2D` | `ppu`, `pixelSnap`, `pixelSnapped` (rounded now or not), `surfacePixelsPerUnit` (steps of the rounding in a unit), the position and the zoom |

Resize the window: the factor jumps from one whole value to the next, the picture stays centered between its bands.

## See also

- [Arcade physics](arcade-physics.md): bodies moved pixel by pixel, in the same units.
- [Follow camera](follow-camera.md): a camera that follows a body without trembling.
- [Options of the player](player-options.md): the page where the player chooses the scrolling.
- [Reference of the commands](../reference/commands.md): `window` and `camera` in full.
