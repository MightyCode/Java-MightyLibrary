# Gauges

A life bar, an icon that recharges, the progress of a loading: a value from 0 to 1 shown as a rectangle cut in two
parts, the filled one and the rest. [[api:GaugeRenderer]] draws it. It is a renderer, not a component of a menu: it takes
neither the mouse nor the focus, so it has its place in a head-up display, over the head of an enemy or in a loading
screen alike.

## A life bar

[[example:GaugeExample#life]]

It is placed like a rectangle: a position, a size in units ([[api:GaugeRenderer#setSize|setSize]]) or in pixels
([[api:GaugeRenderer#setSizePix|setSizePix]]), a [[api:GaugeRenderer#setReferenceDirection|reference point]]. The size is
that of the whole rectangle: only the value changes afterwards, never the size nor the position.

[[api:GaugeRenderer#setColors|setColors]] gives the color of the filled part, then that of the rest, white and
transparent by default. A transparent part is not drawn. A frame around the gauge is another renderer, drawn over it.

[[api:GaugeRenderer#setValue|setValue]] takes any number and keeps it between 0 and 1. It refuses `NaN`, which a division
by a maximum of 0 gives.

## Which way it fills

[[api:GaugeRenderer#setFill|setFill]] takes an [[api:EGaugeFill]]: `LEFT_TO_RIGHT` (the default), `RIGHT_TO_LEFT`,
`BOTTOM_TO_TOP`, `TOP_TO_BOTTOM`, or around the center from the middle of the top side, `CLOCKWISE` and
`COUNTER_CLOCKWISE`. Around the center, an eighth is always in the corner, whatever the shape of the rectangle.

## An icon that recharges

With a program of texture, the gauge shows an image, or a [[api:GaugeRenderer#setTextureRegion|region]] of an atlas; the
colors multiply it. White leaves it unchanged, a dark grey shows what is not ready yet:

[[example:GaugeExample#icon]]

A [[api:Cooldown]] gives the value as it is (see [the wait between two shots](scheduling.md#the-wait-between-two-shots)):

[[example:GaugeExample#progress]]

The gauge does not play the clips of an animation. Draw the animation as usual, and a gauge of color over it, whose
filled part is transparent: a shadow that goes away.

[[example:GaugeExample#clip]]

## A loss shown late

The gauge shows the value it is given, at once. A game that wants it to move smoothly gives it the value of a
[[api:FloatTweening]], with the duration and the curve it likes. Here a second bar, under the life bar, keeps what was
just lost for half a second:

[[example:GaugeExample#lost]]

[[example:GaugeExample#hurt]]

At each tick:

[[example:GaugeExample#late]]

## Pixel art

When the camera rounds its view to the pixel, the border between the two parts is rounded too: to the pixel of the image,
or to that of the camera, with its zoom, for a gauge of color. Each part then keeps at least one pixel between 0 and 1: a
player who has one point of life left still sees a pixel of it. An image drawn smaller than its size may lose this pixel
on the screen. [[api:GaugeRenderer#setPixelSnap|setPixelSnap]] forces the rounding or
turns it off (see [Pixel-perfect display](pixel-perfect-display.md)). Around the center nothing is rounded.

## See also

- [Hold a button, nobody playing](hold-and-idle.md): the time held as a value from 0 to 1.
- [From the menu to the result](menu-to-result.md): the strength of a throw.
- [Later: actions, sequences and phases](scheduling.md): the `Cooldown`.
- [Units of the world](world-units.md): the pixels per unit of an image and of the camera.
