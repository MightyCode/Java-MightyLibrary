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
| [[api:BlurEffect2D]] | blurs over a radius in pixels | `radius` |
| [[api:ShakeEffect2D]] | moves the whole image by a [[api:Shaking2D]] | `offset` |
| [[api:InvertEffect2D]] | shows the negative | |

Every effect also has an `intensity`, from 0 to 1. For an option of accessibility, multiply it by the choice of the
player.

The effects work in pixels of the view, at its virtual size: a blur of 4 pixels looks the same in every window.

## Ambiances

[[example:AmbianceRoom#presets]]

A [[api:ScreenEffectPreset]] gives values to parameters, both found by their names.
[[api:ScreenEffects2D#transitionTo|transitionTo]] fades from the current values to those of the preset; 0 second
applies them at once. A parameter the preset does not name keeps its value, and a new preset takes over a fade from
where it is. [[api:ScreenEffects2D#setCurve|setCurve]] chooses the curve.

A value may also change at each tick, beside the presets:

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
