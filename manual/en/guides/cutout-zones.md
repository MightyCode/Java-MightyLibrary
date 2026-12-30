# Cutout zones

A wall that opens around a magic lantern, a bridge that exists only in its light, a foreground that fades around the
player. A *cutout zone* removes pixels of a layer, or keeps only those, and the engine removes the same pixels from what
is drawn, from what is solid and from what stops the light: the player walks exactly through the hole they see, and
the light goes exactly through it.

!!! note "Experimental"
    The packages `physics.cutout` and `graphics.renderer._2D.cutout` are experimental: their API may still change.

## The three together

[[example:HollowWall#scene]]

One set of zones ([[api:CutoutSet2D]]) is read by the three: the collision grid
([[api:CutoutArcadeGrid]]), the occluder grid of the lighting ([[api:CutoutOccluderGrid]]) and the drawing (the cutout
image of the scene). The same rule of pixels, written once, decides for each of them.

## Zones and shapes

A [[api:CutoutZone2D]] has a shape, a position in whole pixels of the physics, and can be turned off (it then cuts
nothing). [[api:CutoutShapes#circle|CutoutShapes.circle]] and [[api:CutoutShapes#rectangle|CutoutShapes.rectangle]]
are centered on the position. A zone belongs to one set; [[api:CutoutSet2D#of|CutoutSet2D.of(world)]] makes a set in
the pixels of a physics world, so the zones fall on the pixels of the bodies.

## The side kept

[[api:ECutoutSide]] says where the matter of a layer stays:

- `OUTSIDE`: outside the zones. A hollow wall, opened where a zone is.
- `INSIDE`: only inside the zones. A bridge that a zone reveals.

A layer that is never cut (the floor, the real walls) is used as it is, beside the cut ones.

## Drawing

[[api:Scene#enableCutout2D|enableCutout2D()]] gives the scene its [[api:Cutout2D]]; [[api:Cutout2D#setSet|setSet]] names
the zones it draws into its image, once per frame, before the lighting. A draw is cut when its material says which side
it keeps:

- a renderer: [[api:Renderer#setCutout|setCutout(ECutoutSide)]];
- the tiles of a map: [[api:SlicedTileMapRenderer#setCutout(int,ECutoutSide)|SlicedTileMapRenderer.setCutout(slice, side)]],
  one slice per group of layers (an empty object layer between two tile layers of a Tiled map separates them).

A layer cut only in the drawing, without collisions nor shadows, is a foreground that fades around the player: draw it
after the player with `OUTSIDE`. [[api:Cutout2D#setEdge|setEdge]] dithers the inner border of the zones on a few
pixels, a band that softens the edge in pixel art; the band is for the drawing only, the collisions and the shadows cut
the whole zone.

A 2D shader of your game is cut when it calls `cutout2D()` of `utils/cutout2D.glsl`, as the shaders of the engine do
(see [2D lighting and shadows](lighting-2d.md#a-shader-of-your-game-lit)).

## Collisions

A [[api:CutoutArcadeGrid]] cuts an arcade grid: a cell met by a zone blocks only the pixels of its matter left on the
side kept. Stack it over the grid that is never cut with [[api:StackedArcadeGrid]].

The grids of a stack keep the kind of their cells. Planks (one-way cells) under a hollow floor carry the bodies where a
zone opens the floor: at the same height, nobody falls nor jumps at the edge of the hole. Where the floor is whole, it
hides them. A body that stands on both, and asks to drop through, stays up while a pixel of the floor carries it.

When a zone moves away from a body standing in a hollow wall, the wall closes on it: the body is caught, and your
listener decides what to do (move it out to the nearest free place, or refuse the move of the zone). See
[Arcade physics](arcade-physics.md#when-the-grid-changes-under-a-body).

## Shadows

A [[api:CutoutOccluderGrid]] cuts an occluder grid of the lighting the same way: the light goes through the hole of a
hollow wall, and a bridge makes a shadow only where it exists. Give it the same base grid and the same side as the
collision grid, and both stop the same pixels.

## Zones carried by entities

A [[api:Cutout2DComponent]] carries a zone with its entity, in the set of its world
([[api:EntityWorld#setCutouts|setCutouts]]): at the pixel corner of the body of the entity when it has one, so the zone
is the one of the last step of the physics. Step the physics before you update the world.

An object picked up keeps its zone: take its body out of the physics
([[api:ArcadeBodyComponent#setSolid|setSolid(false)]]) and attach the entity to the one that holds it
([[api:Entity#attachTo|attachTo]]). The zone follows it without a tick of delay. Put down, `detach()` then
`setSolid(true)`: the body, and the zone, are back where the object was held.

In Lua, the declarable `cutout` does the same (the page [Lua API](../reference/lua-api.md) lists its fields).

## Look at it while it runs

The command `cutout` shows the image, its zones and its band; `cutout show` draws the image in cyan over the view,
`cutout edge 2` changes the band. With `light show occlusion` and the debug drawing of the physics, the three images
should match. The page [Commands](../reference/commands.md) has them all.

## See also

- [2D lighting and shadows](lighting-2d.md): the lights the cut walls let through.
- [Arcade physics](arcade-physics.md): the grids and the bodies.
- [Tiled maps](tiled-maps.md): the layers and slices of a map.
- [Entities](entities.md): the components of an entity.
