# Scrolling backgrounds

A ground that slides under a tank, a sky behind a ship, a wall as long as the level: one small image repeated side by
side, moved without a seam. The engine has two pieces for it: [[api:RepeatedImageRenderer]] fills a rectangle with the
image, [[api:Scroll2D]] gives it an offset that moves. They are apart because the same scroll often moves more than the
image: the tracks left on the ground, a rock placed on it.

## Fill a rectangle

[[example:ScrollingGround#ground]]

The renderer is placed like a rectangle: a position, a size in units ([[api:RepeatedImageRenderer#setSize|setSize]]) or in
pixels of the image ([[api:RepeatedImageRenderer#setSizePix|setSizePix]]), a
[[api:RepeatedImageRenderer#setReferenceDirection|reference point]], a rotation. The copies are cut at its borders, and
only those in view are drawn.

- [[api:RepeatedImageRenderer#setTextureRegion|setTextureRegion]] repeats a part of the texture, such as one floor of an
  atlas, without its neighbours. The card alone can only repeat a whole texture: that is why the renderer draws the
  copies itself.
- [[api:RepeatedImageRenderer#setImageScale|setImageScale]] sizes the copies, not the rectangle.
- [[api:RepeatedImageRenderer#setOffset|setOffset]] moves the image by hand, in pixels of the image, to the right and to
  the bottom.

## Make it scroll

[[example:ScrollingGround#scroll]]

The speed is in units per second. The scroll moves at each tick with the time of the game, as your entities do: a rock
that moves at the same speed stays on its place of the ground, even on a slow machine. It stops in a pause and slows
down in a slow motion; [[api:Scroll2D#setClock|setClock]] gives it another clock (see
[The time of the game](game-time.md)). Between two ticks, it is drawn where it is at that moment: it stays smooth on a
fast screen. It can run for hours, the image stays exact.

Change the speed at each tick to start or stop smoothly:

[[example:ScrollingGround#start]]

[[api:Scroll2D#setOffset|setOffset]] jumps to a place at once. [[api:Scroll2D#x|x()]] and [[api:Scroll2D#y|y()]] give the
offset, in units, to place your own objects on the ground.

## Leave marks on it

[[api:Scroll2D#drive|drive]] moves a [[api:ParticleFrame2D]] with the scroll: the particles placed in this frame stay on
the same pixel of the ground.

[[example:MarksOnTheGround#marks]]

Add the scroll to the scene, and update your particles after `super.update()`: updated before the scroll, the marks would
be a tick late on the ground.

The [one-shot effects](animations.md#with-entities) of a world of entities, such as an explosion on the ground, take the
same frame: `new EffectOptions().frame(frame)`.

## Pixel art

When the camera rounds its view to the pixel, the offset is rounded to the pixel of the image too, so that the ground
does not shimmer; on a [surface as fine as the window](pixel-perfect-display.md#scrolling-by-screen-pixels), to the part
of that pixel the window can show. [[api:RepeatedImageRenderer#setPixelSnap|setPixelSnap]] forces it or turns it off (see
[Pixel-perfect display](pixel-perfect-display.md)). Several backgrounds at different speeds gain the most from the fine
surface: each goes forward by its own pixels of the window, instead of jumping by a large pixel at its own moment (see
[Let the player choose](pixel-perfect-display.md#let-the-player-choose)). The marks are not rounded: with an image scale above 1, turn the
rounding off if you see them slide on the ground.

## Repeat a texture by itself

A whole texture can also repeat by itself, for a shape of yours or a shader that reads beyond its borders. Say it in
`textures.json`:

[[example:assets/ground/textures/textures.json]]

`"wrap"` is `"repeat"` or `"clamp"` (the color of the border goes on). Without it, the quality decides: `pixelart`
repeats, `realistic` and `linear` do not. In code, it is [[api:TextureData#setWrap]], before the texture is loaded. Then
move its coordinates beyond 0 to 1:

[[example:ScrollingGround#wrap]]

Give `"wrap": "repeat"` this way to a smooth texture whose copies must blend into each other: the copies of a
`RepeatedImageRenderer` are read each on its own, and a smooth texture may show a thin line between two of them.

## See also

- [Particles](particles.md): the effects of the marks.
- [Tiled maps](tiled-maps.md): the image layers of a map, repeated and in parallax.
- [Units of the world](world-units.md): the pixels per unit of an image.
