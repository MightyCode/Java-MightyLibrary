# 2D lighting and shadows

Light a dark room with torches, let the walls of the map stop their light, keep a HUD bright over it. The 2D lighting
of the engine draws its lights into a *light image* once per frame, then every 2D draw of the world multiplies its
color by the light found under its pixel. The lights add up, so a hundred torches cost a hundred quads, not a hundred
passes over the screen.

!!! note "Experimental"
    The package `graphics.renderer._2D.light` is experimental: its API may still change.

## A lit scene

[[example:LitRoom#scene]]

[[api:Scene#enableLighting2D|enableLighting2D()]] gives the scene its [[api:Lighting2D]], in `launch`; the engine frees
it with the scene. The *ambient* light ([[api:Lighting2D#setAmbient|setAmbient]]) is what a pixel receives without
any light: a dark blue makes a night. A [[api:PointLight2D]] brightens a rectangle centered on its position, in world
units, faded from its center to its edge.

The image is drawn by `setVirtualScene()`, before the world, with the camera of the scene: draw the world after it,
as every scene does. A text or a HUD drawn with the screen camera ([[api:Scene#screenCamera2D|screenCamera2D()]]) is
never lit: the lighting belongs to the camera of the world.

The image has the size of the picture of your game, in virtual pixels: the light and its shadows are made of the same
large pixels as your art. They stay so, and stay stuck to the world, when the view
[scrolls by screen pixels](pixel-perfect-display.md#scrolling-by-screen-pixels).

## Point lights

- Its color is given in sRGB, like the colors of your sprites; the engine adds the lights in linear values, so two
  lights side by side add up as light does. [[api:Light2D#setIntensity|setIntensity]] multiplies it, above 1 for a
  light brighter than its color.
- [[api:PointLight2D#setFalloff|setFalloff]] shapes how it fades: `(1 - distance)^exponent`, 2 by default, 0 for a
  flat rectangle. Different widths and heights make an ellipse; [[api:PointLight2D#setRotation|setRotation]] turns it.
- [[api:PointLight2D#setSource|setSource]] gives a size to what makes the light, in world units: a sphere, an oval, a
  neon tube. The light is full over it and fades from its edge to the edge of the light, as far on every side. Without
  it, the light comes from one point, and is brightest there only. Give it the size of the lamp you draw, and a light
  larger than it by the same distance on both sides: `new PointLight2D(40 + 200, 16 + 200).setSource(40, 16)`.
- [[api:PointLight2D#setTexture|setTexture]] gives it a pattern (a halo, a stained glass), multiplied by its color;
  [[api:PointLight2D#setTextureRegion|setTextureRegion]] reads a part of the texture, a frame of a sheet you change by
  hand to animate it.
- [[api:Light2D#setEnabled|setEnabled(false)]] turns it off and keeps it in the lighting.

## What receives the light

Each draw chooses what it receives, with [[api:Renderer#setLightReception|setLightReception]] and
[[api:ELightReception2D]]: `FULL` (the lights and the ambient), `AMBIENT` (the ambient alone: a far background),
`NONE` (nothing: an emissive draw, the flame of a torch, a glowing window). The default, `INHERIT`, lights what is
drawn with the camera of the lighting and leaves the rest as it is. A layer of a Tiled map chooses it in the editor, by
its property `LightReception` ([Tiled maps](tiled-maps.md#the-light-on-a-layer)).

## Light in the air

A light in a dusty room shows in the air, over the dark parts too.
[[api:Light2D#setAirIntensity|setAirIntensity]] gives it that glow, drawn again over the world when your scene calls
[[api:Lighting2D#drawAir|drawAir()]] after the world and before its HUD. [[api:Lighting2D#setDither|setDither(true)]]
breaks the bands of a dark gradient with a fine pattern.

## Lights of a map and of entities

A light carried by an entity follows it: [[api:Light2DComponent]] puts its light in the lighting of the world of the
entity ([[api:EntityWorld#setLighting2D|setLighting2D]]) and moves it with the entity, carrier included. Its
[[api:Light2DComponent#setPattern|setPattern]] plays the frames of a clip of a set of animations as the pattern of the
light: a flame that flickers.

The light objects of a Tiled map become such entities when the game registers [[api:MapLightFactory]] for their class
(`Light`, for example): their color, intensity, texture, glow in the air, shadows, look of the walls (`OccluderLight`)
and edge of the shadows (`ShadowEdge`) are properties of the object, their size the box of the object, or the properties
`Width` and `Height` of a point object (see [Entities](entities.md)). [[api:MapOccluderFactory]] does the same for what
stops the light ([Shadows](#shadows)).

## A dark room

The ambient light is the one of the whole view. A room that stays dark by day, a cellar, a lit clearing in a night have
their own: an [[api:AmbientLightZone2D]] replaces the ambient light in a rectangle of the world.

[[example:DarkCellar#scene]]

- **The lights are added** to the ambient light of the zone, as elsewhere: the lantern lights the black cellar. A draw
  that receives the ambient light alone (`AMBIENT`, a background) is darkened too, and stays dark next to a torch.
- **Edges**: sharp by default, on the pixels of the rectangle, so a zone drawn against a wall never spills over it.
  [[api:AmbientLightZone2D#setEdgeFade(float,float,float,float)|setEdgeFade]] fades each edge on its own, inward: give
  a width to the open side of a passage and 0 to the walls. The fade looks even to the eye, not a dark band with a
  bright end.
- **Overlaps**: only one zone is seen at a point, the one of the largest
  [[api:AmbientLightZone2D#setOrder|order]], then the last added. A faded edge shows what is under it, another zone or
  the ambient light of the view: this is why the kitchen of the example goes on under its corridor.
- [[api:AmbientLightZone2D#setEnabled|setEnabled(false)]] turns it off (the lamp of the room is on), and
  [[api:AmbientLightZone2D#setRotation|setRotation]] turns it around its center.

**On an entity**, an [[api:AmbientLightZone2DComponent]] carries a zone of the size of the entity (or its own) in the
lighting of its world. **In a Tiled map**, register [[api:MapAmbientLightZoneFactory]] for a class (`Darkness`, for
example) and draw rectangles, turned or not:

| Property | Value | Default |
|---|---|---|
| `Color` | the ambient light, a color | black |
| `Level` | the same as a gray, from 0 to 1, instead of `Color` | |
| `Order` | the largest wins where zones overlap | 0 |
| `EdgeFade` | how wide the four edges fade, in units of the world | 0 (sharp) |
| `EdgeFadeLeft`, `EdgeFadeTop`, `EdgeFadeRight`, `EdgeFadeBottom` | one edge, instead of `EdgeFade` | |
| `Enabled` | on from the start | true |

**In Lua**, an entity declares an `ambientLight` component ([Lua API](../reference/lua-api.md)): `components = {
ambientLight = { color = "#101018", edgeFade = { 0, 0, 2, 0 } } }`, then `self.ambientLight:setEnabled(false)`.

Without a zone in the view, nothing more is drawn. While one is seen, the zones are drawn into a second image too, as
large as the light image and made at the first one: the ambient light alone, for the `AMBIENT` draws.

## Shadows

A light stops at the walls when it has shadows ([[api:Light2D#setShadows|setShadows(true)]]). The occluders of the
lighting are drawn into an *occlusion image* around the view, then each lit pixel walks from the light to itself and
stays dark when a wall is in the way. Only the lights with shadows pay for it; a light without shadows goes through
everything.

[[example:ShadowedRoom#scene]]

- **Grids**: a grid of cells stops the light where its cells are solid. [[api:OccluderGrids#of(IArcadeGrid,float)|OccluderGrids.of]]
  reads an arcade grid (the walls your bodies collide with stop the light by the same pixels);
  [[api:TileMapOccluderGrid#ofProperty|TileMapOccluderGrid.ofProperty]] reads the tiles of a map that have a property
  (`Opaque`, for example). A tile changed is seen at the next frame.
- **Occluders**: an [[api:Occluder2D]] is a rectangle, turned around its center with
  [[api:Occluder2D#setRotation|setRotation]], turned off to let the light through (a door).
  An [[api:Occluder2DComponent]] carries one with its entity (a moving platform casts its shadow), or several
  ([[api:Occluder2DComponent#addBox|addBox]]). In a Tiled map, register [[api:MapOccluderFactory]] for a class
  (`Occluder`, for example): a rectangle, turned or not, becomes such an entity; a tile object stops the light where the
  collision boxes of its tile are drawn.
- **Depth**: [[api:Lighting2D#setShadowDepth|setShadowDepth]] lets the light go a few pixels into a wall, under the
  faces it reaches: full on the face, it fades to nothing at that depth; 0 keeps the walls dark.
  Counted in pixels of the camera at zoom 1: zoomed, the band grows with the world.
  [[api:Light2D#setShadowDepth|Light2D.setShadowDepth]] gives one light its own.
- **Look of the walls**: [[api:Lighting2D#setOccluderLight|setOccluderLight]] chooses how the light looks inside what
  stops it, for the lighting or for [[api:Light2D#setOccluderLight|one light]]. What is behind stays in the shadow.
  A wall that holds the center of a light is lit whole, whatever the look.

| [[api:EOccluderLight2D]] | Inside the first wall the light meets |
|---|---|
| `FADE` (default) | full on the lit faces, fading to nothing at the shadow depth |
| `DARK` | nothing: a sharp limit at the outline, whatever the depth |
| `LIT` | lit whole, whatever its thickness; tiles that touch each other are one wall |

The edge of a shadow is a stair of pixels, right for a pixel art. For shapes drawn smooth,
[[api:Lighting2D#setShadowEdge|setShadowEdge(EShadowEdge2D.SMOOTH)]] anti-aliases it, for the lighting or for
[[api:Light2D#setShadowEdge|one light]]: one pixel of the view wide, at any zoom. The light image then takes up to twice
the GPU time. Only the shadow is smoothed, not the outline of what casts it: draw the shape itself with a vector
renderer ([[api:PolygonRenderer]], for example), as the light stops at the pixels of the occlusion image.

A light that comes from one point has shadows as sharp near what casts them as far from it. With a size
([[api:PointLight2D#setSource|setSource]]), their edge is soft, wider as the shadow goes away from what casts it, and
such a light costs several times one of a point: keep it for the lamps the player looks at. The cost grows with the size
of the lights with shadows on the screen: a small torch is cheap, a light that covers the screen is not.
[[api:Lighting2D#setShadowsEnabled|setShadowsEnabled(false)]] turns them all off (an option of the settings of your
game).

## Lights from Lua scripts

An entity written in Lua declares its light like its body: a `light` component with its size, color, intensity, glow,
shadows, their edge (`shadowEdge`), the look of the walls it meets (`occluderLight`), the size of its source, and the
set and clip of its pattern; an `occluder` component stops the light, turned by its `rotation` in degrees; with `tile`, where the collision boxes of
a tile are drawn ([A body drawn on a tile](entity-scripts.md#a-body-drawn-on-a-tile)). The torch of
the page [Entity scripts](entity-scripts.md#animate-create-and-wait) is such an entity; the page [Lua
API](../reference/lua-api.md) lists their fields and functions.

## Write your own light

The lights of the engine are points. A cone, a beam or a light of any shape is a subclass of [[api:Light2D]] that gives
its box and draws itself. Here a cone that turns, drawn by the batch in the format of the lights of the engine, with
its own fragment shader:

[[example:ConeLightRoom#light]]

- [[api:Light2D#bounds|bounds]] gives the box it can light at a place, in world units: the engine leaves out a light
  whose box is out of the view, and grows the occlusion image to the boxes of the lights with shadows.
- [[api:Light2D#draw|draw]] adds the light into the image, through the camera it is given (not
  `lighting.getCamera()`: the image can be drawn by another one): its own material, blended `ADDITIVE`, asked with the
  reception `NONE` (a light receives no light), the color given by `linearColor` multiplied by the intensity.
- For its shadows, [[api:Lighting2D#bindOcclusion|bindOcclusion]] gives its material the occlusion image at each
  drawing (the image grows when the lights reach farther), [[api:Lighting2D#shadowOf|shadowOf]] gives the values its
  vertices carry and [[api:IOcclusion2D#toOcclusion|toOcclusion]] their place in the image; its shader stops the light
  with `shadow2D(fragment, shadow)` of `utils/shadow2D.glsl`, or `softShadow2D` for a source with a size: `shadow` is
  the attribute `aShadow`, passed as it is.
- The material is yours: free it when the light leaves (here when the scene unloads).

Its shader reads the vertices of [[api:BatchFormats#LIGHT|BatchFormats.LIGHT]] with the vertex shader of the engine.
Its entry of `shaders.json` names itself as its batch program, and the plugin of the game registers that format for it:

[[example:ConeLightRoom#plugin]]

[[example:assets/cone/shaders/shaders.json]]

[[example:assets/cone/shaders/cone/coneLight2DF.glsl]]

The half angle of the cone is a value of its material: one state of the batch per cone. Many cones of different
angles would rather carry it in their vertices, with a format and a vertex shader of their own.

## Write your own occluder

A triangle, a polygon, the mask of a sprite: an [[api:IOcclusionDrawer]] draws what you want into the occlusion
image, after the grids and the occluders ([[api:Lighting2D#addOcclusionDrawer|addOcclusionDrawer]]). A pixel whose red
is above one half stops the light. Here a triangle that turns, drawn white by the batch, and drawn again in the world
with its color:

[[example:TriangleOccluderRoom#drawer]]

[[example:TriangleOccluderRoom#scene]]

The camera given shows the world as the camera of the lighting does, its zoom and its rotation included, a little
farther on each side when a light out of the view needs it: draw your shape in world units through it, by the same
vertices as in the world, and its shadow starts at its last pixel. To draw only what it shows, ask it: its
`screenToWorld` counts from the corner of the image, not of the window.

## Draw freely into the light image

An [[api:ILightImageDrawer]] ([[api:Lighting2D#addImageDrawer|addImageDrawer]]) draws into the light image after the
lights: the shaft of light under a window, a gradient of dawn, a light that is not a quad. Draw with a material
blended `ADDITIVE` (the engine sets no blending: another one would erase the lights drawn before), in linear values,
through the camera it is given; nothing stops these draws. A renderer of yours drawn there takes that camera at each
call (`setReferenceCamera(camera)`): it can be another one at the next frame.

## A shader of your game, lit

A 2D shader you write is lit only if it asks for it: include `utils/light2D.glsl` and pass its color through
`lit2D`, as the shaders of the engine do; include `utils/cutout2D.glsl` and call `cutout2D()` first, and it is cut by
the [cutout zones](cutout-zones.md) too.

```glsl
#include "utils/light2D.glsl"
#include "utils/cutout2D.glsl"

void main() {
    cutout2D();
    FragColor = lit2D(myColor());
}
```

Without the uniform `mlLightMode`, a shader is never lit, without an error.

## Look at it while it runs

The command `light` shows the state of the lighting: its lights and those drawn, the lights with shadows, the zones of
ambient light, the time of the image on the CPU (and the part spent placing the lights) and on the GPU. `light shadows off` compares the cost
without shadows, `light edge smooth` the two edges, `light show occlusion` draws the occlusion image in red over the
view, `light off` the scene unlit. `stats` gives the same times averaged over a second. The page
[Commands](../reference/commands.md) has them all.

## See also

- [Cutout zones](cutout-zones.md): walls that open around an object, the same pixels drawn, solid and in the shadows.
- [Arcade physics](arcade-physics.md): the grids of the bodies, read as occluder grids.
- [Tiled maps](tiled-maps.md): the tiles, the objects and the backgrounds of a map.
- [Entities](entities.md) and [Entity scripts](entity-scripts.md): lights carried by the entities, in Java or in Lua.
- [Extending](../extending/index.md): the other parts of the engine you can replace.
