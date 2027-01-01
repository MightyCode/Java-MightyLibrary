# Full screen effects

A room that turns red when danger comes, dark edges that beat with the music, a white flash at the lightning, a blur
under the menu. A *full screen effect* reads the image your scene has drawn and writes it again, changed. The effects
of a scene form a *chain*: each one works on the result of the one before.

!!! note "Experimental"
    The package `graphics.renderer._2D.screeneffect` is experimental: its API may still change.

## A chain

[[example:AmbianceRoom#launch]]

[[api:Scene#enableScreenEffects2D|enableScreenEffects2D()]] gives the scene its [[api:ScreenEffects2D]], from
`launch()` on; it is deleted with the scene. The effects are applied in the order you add them, because the order
changes the picture: a vignette added before a grading is graded too.

An empty chain costs nothing, and neither does an effect that has nothing to do: it is skipped while it is turned off
([[api:ScreenEffect2D#setEnabled|setEnabled]]), while its intensity is 0, and while its shader loads.

## Before the interface

[[example:AmbianceRoom#display]]

[[api:ScreenEffects2D#apply|apply()]] applies the chain to what is drawn so far: what you draw afterwards stays sharp
and in its own colors. Call it once per frame, between `setVirtualScene()` and `setAndDisplayRealScene()`. Without the
call, the chain is applied at the end of the surface, interface included.

## The effects of the engine

| Effect | What it does | Its parameters |
|---|---|---|
| [[api:ColorGradingEffect2D]] | replaces each color by the one of a table | `lut` |
| [[api:VignetteEffect2D]] | darkens the edges, or colors them | `radius`, `softness`, `color` |
| [[api:ColorVeilEffect2D]] | mixes the image to a color; a flash that falls back by itself | `color`, `amount` |
| [[api:BloomEffect2D]] | makes the bright colors glow around them | `threshold`, `knee`, `strength`, `spread`, `tint` |
| [[api:BlurEffect2D]] | blurs over a radius in pixels | `radius` |
| [[api:ShakeEffect2D]] | moves the whole image by a [[api:Shaking2D]] | `offset` |
| [[api:InvertEffect2D]] | shows the negative | |

Every effect also has an `intensity`, from 0 to 1. For an option of accessibility, multiply it by the choice of the
player.

The effects work in pixels of the view, at its virtual size: a blur of 4 pixels looks the same in every window.

## Make the lights glow

[[api:BloomEffect2D]] makes a halo of light around what glows: a lamp, a magic projectile, a neon sign, whatever its
shape. Add it before the grading, as in the chain above, so that the table also grades the glow.

You choose what glows, draw by draw:

[[example:AmbianceRoom#glow]]

[[api:Renderer#setGlow|setGlow]] multiplies the color of the draw, before the light of the scene: a gem glows in the
dark, and a white wall beside it does not. What you draw over it hides its glow. The halo of a small shape is weaker
than the one of a large shape of the same color, as it gives less light: raise its glow, 8 or 12 for a few pixels, 1 or
2 for a large lamp.

The bright colors of the image glow too, those above a threshold. Raise it to 1 to keep only your choice: with nothing
that glows in the view, the effect then costs nothing. The values of the bloom, for the presets or for
`setThreshold` and the others:

- `threshold`: a color glows when the largest of its red, green and blue goes past it. A pure red glows as a white
  does. Keep the colors of your backgrounds below it.
- `knee`: how progressively a color starts to glow above the threshold. At 0 it glows at once, and what crosses the
  threshold flickers.
- `strength`: how much of the glow is added. At 0 the effect costs nothing.
- `spread`: how far the glow goes, from 1 to 6; each step doubles the distance and adds two passes on smaller images.
  The glow gets wider, not brighter.
- `tint`: the color the glow is multiplied by.

The threshold reads the image the screen shows, where no color goes above white: a white wall and the sun are the same
for it, and the [2D lighting](lighting-2d.md) counts: a dull object under a strong lamp goes past it. When that is not
what you want, use `setGlow` and a threshold of 1.

A lamp lights the scene by its [light](lighting-2d.md#point-lights), and its halo comes from the bloom: give the light a
source of the size of the lamp, and the lamp a glow.

`setGlow` works with the 2D shaders of the engine; a shader of your game glows when it includes `utils/light2D.glsl` and
passes its color through `lit2D`. A draw blended `MULTIPLY` never glows.

## Ambiances

[[example:AmbianceRoom#presets]]

A [[api:ScreenEffectPreset]] gives values to parameters, both found by their names.
[[api:ScreenEffects2D#transitionTo|transitionTo]] fades from the current values to those of the preset; 0 second
applies them at once. A parameter the preset does not name keeps its value, and a new preset takes over a fade from
where it is. [[api:ScreenEffects2D#setCurve|setCurve]] chooses the curve.

### An ambiance in a file

An ambiance is a matter of trial and error: put it in a file `.screeneffects`, anywhere in your resources, and it is a
resource named by its file name.

[[example:assets/ambiance/screeneffects/danger.screeneffects]]

The effects are found by their name, then the parameters. A value is a number, a vector `[x, y]` of 2 to 4 numbers, a
color `"#RRGGBB"` or `"#RRGGBBAA"`, or the name of the texture of a table. That texture is loaded along with the
preset: your batch lists the preset only.

[[example:AmbianceRoom#presetFile]]

[[api:ScreenEffects2D#transitionTo(ScreenEffectPresetData,float)|transitionTo]] takes the
[[api:ScreenEffectPresetData]] as it takes a preset. The chain then follows the file: save it while the game runs in
debug mode, and the ambiance on the screen takes its new values at once. A parameter you remove from the file keeps its
value until another preset names it.

The file sets values only. Your code still chooses the effects and their order, and a value for an effect that the
chain does not have is left out with a warning.

### A value that moves

A value may change at each tick, beside the presets:

[[example:AmbianceRoom#update]]

Do not give the same parameter to a preset and to such a code: the last one written wins. Here the presets have the
radius of the vignette, and the code its intensity.

The fades and the flashes follow the clock of the game: they wait while the game is paused.
[[api:ScreenEffects2D#setClock|setClock]] gives them another one.

## Grade with a table

A color lookup table is an image: a strip of slices that holds the color to show for each color. You make it without
any formula:

1. Write the neutral strip, which changes nothing, with the command `effects neutral`.
2. Paste it in a corner of a capture of your game, in an image editor.
3. Change the colors of the whole image until you like it (curves, hue, contrast: not a blur nor a local filter).
4. Cut the strip out, at its place, and save it as a PNG.

Declare it in `textures.json` as data, with a linear filter, and load it with a batch as any texture:

[[example:assets/ambiance/textures/textures.json]]

The engine reads the size from the height: 256 × 16, 1024 × 32. An image of other proportions is refused with a
warning. Two tables of the same size are mixed during a fade; of different sizes, the second one replaces the first at
once.

## Write your own effect

An effect is a subclass of [[api:ScreenEffect2D]] and a fragment shader:

[[example:AmbianceRoom#effect]]

Declare the parameters in the constructor or in fields, with [[api:ScreenEffect2D#number|number]],
[[api:ScreenEffect2D#vector|vector]], [[api:ScreenEffect2D#color|color]] or [[api:ScreenEffect2D#lut|lut]]: each has a
name for the presets and the uniform it is sent to. They are then faded, listed and changed by the debug tools as those
of the engine. Four hooks do the rest:

- [[api:ScreenEffect2D#passes|passes]]: how many times the shader runs this frame, each time on the result of the
  previous one (`mlPass` tells which). 0 skips the effect.
- [[api:ScreenEffect2D#update|update]]: at each tick. What moves in time moves here, never while drawing.
- [[api:ScreenEffect2D#prepare|prepare]]: before each pass.
- [[api:ScreenEffect2D#linear|linear]]: `true` to work on linear light, as a blur does; by default the shader sees the
  colors as an image editor shows them.

The shader includes `utils/screenEffect.glsl`: `screenIn` reads the image, `screenOut` writes the result, and both
convert the colors for you.

[[example:assets/ambiance/shaders/ambiance/heatHazeF.glsl]]

It is linked with the vertex shader of the engine:

[[example:assets/ambiance/shaders/shaders.json]]

## An effect with work surfaces

A wide blur at the full size of the view is slow. Do it on a smaller image, then mix the result with the sharp one:
the effect needs surfaces of its own, and each pass says where it reads and where it writes.

[[example:AmbianceRoom#routed]]

[[api:ScreenEffect2D#surface|surface]] declares a surface by its scale, a part of the size of the view in virtual pixels.
The engine makes
it before the first pass that writes in it, follows the size of the view and frees it with the chain. It keeps its content
from a frame to the next one, so an effect can also use what it drew before.

[[api:ScreenEffect2D#route|route]] is asked for each pass, and fills its [[api:ScreenEffectRoute]]:

| Call | What the pass does | Without it |
|---|---|---|
| `write(surface)` | writes in this surface | needed for each pass but the last one |
| `read(surface)` | `screenIn` reads this surface | it reads what the previous pass wrote |
| `readInput()` | `screenIn` reads the image the effect received | the same |
| `addImage(uniform, unit, surface)` | its shader reads this surface too | |
| `addInput(uniform, unit)` | its shader reads the image the effect received too | |
| `setBlendMode(mode)` | mixes with what the surface holds | it replaces it |
| `readFine()` | reads every pixel of a [fine surface](#on-a-surface-as-fine-as-the-window) | a pass that writes in a surface reads one per virtual pixel |

The last pass always writes the image of the chain: do not give it a surface nor a blend mode. A pass cannot read the
surface it writes in. Give each image added its own texture unit, from 1 and not one of a table of the effect. A route
that breaks a rule is reported once in the log, and the effect is skipped.

One shader does all the passes: `mlPass` is the number of the pass, `mlPassCount` how many there are, and
`mlTexelSize` the size of a virtual pixel in the image read. Read an image added by the route with `screenAt`, which
converts its colors as `screenIn` does:

[[example:assets/ambiance/shaders/ambiance/dreamF.glsl]]

## On a surface as fine as the window

A game may draw on a surface [as fine as its window](pixel-perfect-display.md#scrolling-by-screen-pixels), several of its
pixels in each virtual pixel. Your effects keep their look there without a change, as long as they count in
`mlTexelSize`: a blur of 4 pixels is a blur of 4 virtual pixels.

- **The work surfaces** keep their size. The passes that write in them read the image reduced to one pixel per virtual
  pixel, as if the surface were the small one; the last pass reads the fine image, and keeps it sharp.
- **What moves the image** moves it by a whole number of pixels: multiples of `mlTexelSize`, or of `screenPixel()`, the
  size of one pixel of the image read, for a movement as fine as the screen. [[api:ShakeEffect2D]] does the latter.
- **What depends on a row or a column** takes the whole virtual pixel, as the haze above with `floor`: otherwise a wave
  cuts the large pixels of your art.
- **What must see each pixel** before a mean, as the threshold of a glow does, asks for the fine image with `readFine()`,
  and reduces it itself: [[api:ScreenEffect2D#pixelScale|pixelScale()]] gives the pixels of a virtual pixel along each
  side.

## Look at it while it runs

The command `effects` shows the chain, its values and its cost; `effects effect blur off` turns one off,
`effects intensity grading 0.5` changes how much of it you see, `effects preset danger 2` applies again a preset the
scene has used. Each parameter is also a [tweakable value](tweak-values.md) of the group `screen_effects`: once
changed, it holds, whatever the game gives, until you reset it. The page [Commands](../reference/commands.md) has them
all.

## See also

- [Tweakable values](tweak-values.md): find the right numbers while the game runs.
- [2D lighting and shadows](lighting-2d.md): light the world before the effects change its image.
- [Pixel-perfect display](pixel-perfect-display.md): the virtual size the effects work at.
