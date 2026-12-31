# Follow camera

Most 2D games move their camera with the player: smoothly, without showing what is out of the level, and without the
player trembling on the screen. [[api:FollowCamera2DComponent]] does it for a [[api:Camera2D]]: give it a target,
and it follows it at each tick.

## Follow the player

[[example:Platformer#camera]]

Add it to the scene as an updatable:

[[example:Platformer#follow]]

It follows in `postUpdate`, after the `update` of your scene where the player moved: the camera uses the position of
this tick, never the one of the tick before. It counts in the units of its camera (tiles here, see
[Pixel-perfect display](pixel-perfect-display.md)), and releases its settings when the scene ends.

## What it does at each tick

1. **Target**: [[api:FollowCamera2DComponent#setTarget(ITarget2D)|setTarget]] takes an
   [[api:ITarget2D]], a function that writes the point followed into the vector it receives, read at each tick
   without allocation. Give the point where the body is drawn: its pixel, not its exact position. A target `null`
   leaves the camera where it is. [[api:FollowCamera2DComponent#setOffset|setOffset]] adds a fixed offset, in units:
   `(0, -1)` looks a tile above the player.
   Between two ticks, a camera stuck to its target (or pushed by the edge of its dead zone) is drawn at the target as
   drawn plus its gap: give the target its [[api:ITarget2D#drawPosition(Vector2f)|drawPosition]] too (the
   drawn point of the body or the entity, [[api:Entity#drawPosition(Vector2f)|Entity.drawPosition]]); a target that
   gives only `position` is shown at the state of the tick while its sprite moves on.
   [[api:Entity#centerTarget()|Entity.centerTarget]] and [[api:ArcadeBody#centerTarget()|ArcadeBody.centerTarget]]
   are such targets, ready to use, for the center of an entity or a body. They give a third point too,
   [[api:ITarget2D#steadyPosition(Vector2f)|steadyPosition]], which a smoothed camera reads in a slow motion: a body
   steps every few ticks there, and this point advances at each tick. A camera that smooths, waits
   in its dead zone or stops at a bound goes from its position of the last tick to the one of this tick, and holds
   where it is in a pause of its clock. Each axis does one or the other on its own: a player that runs and jumps
   stays still in width on the screen.
2. **Dead zone**: [[api:FollowCamera2DComponent#setDeadZone|setDeadZone]] is a rectangle centered on the view, in parts
   of the view: `(0.1, 0.2)` is 10 % of its width and 20 % of its height. The target moves in it without moving the
   camera: a small step or a jump does not shake the view.
3. **Bounds**: [[api:FollowCamera2DComponent#setBounds|setBounds]] keeps the view inside the room, in units: the
   camera stops at its walls. On an axis where the room is smaller than the view, the camera stays on the center of the
   room. Change the bounds when the target changes room, then call `snapToTarget`.
4. **Smoothing**: [[api:FollowCamera2DComponent#setSmoothing(float)|setSmoothing]] is the time, in seconds, to cover
   90 % of the gap to the target; 0 sticks to it. The result is the same whatever the length of the tick. A value per
   axis is possible: slower vertically, for example.
5. **Rounding**: when the camera rounds its view to the pixel (a window in `INTEGER`), the gap between the camera
   and where it wants to be is rounded to the pixel of the screen, instead of the position of the camera.
6. **Shake**: [[api:FollowCamera2DComponent#shake|shake()]] is the [[api:ShakeCamera2DComponent]] of the camera:
   `shake(seconds, amplitudeX, amplitudeY)` (or a [[api:Shaking2D]] of your own) adds a shake (an explosion, a hit)
   after the bounds, until it ends. Its offsets are drawn at random, in the stream `effects()` of the engine
   ([Random draws](random.md)); `new FollowCamera2DComponent(camera, random)` takes another generator. A camera that
   follows nothing is shaken by a `ShakeCamera2DComponent` added to the scene.

[[api:FollowCamera2DComponent#snapToTarget|snapToTarget()]] jumps to the target at once, without smoothing, dead zone,
lookahead nor vertical lock: at the start of a level, when the player appears again, when the camera changes room.

The camera moves by the fixed duration of a tick at the pace of the game clock: the same step at each tick at the
normal speed (a long tick too), a shorter one in a slow motion; in a pause or a freeze it holds, and its shake with it.
A world that has its own clock (a child clock, paused alone) gives it with
[[api:FollowCamera2DComponent#setClock|setClock]]; the real clock keeps the camera going in a pause.

## Look ahead, and leave the jumps alone

Two more settings, off by default, for a player that runs and jumps:

[[example:Platformer#runner-camera]]

- [[api:FollowCamera2DComponent#setLookahead|setLookahead]] aims the point the target would reach in this time at its
  speed: the faster it goes, the more the view shows what comes, up to a quarter of the view. The camera comes back on
  the target when it stops. [[api:FollowCamera2DComponent#setLookaheadSmoothing|setLookaheadSmoothing]] is the time a
  change takes, half a second by default: a player that turns back does not throw the view on the other side.
- [[api:FollowCamera2DComponent#setVerticalLock|setVerticalLock]] keeps the height of the camera while the target is in
  the air, and goes to the new one at the landing: give the camera a vertical smoothing, or it jumps there. The second
  value is the part of the view the jump stays in. A target that leaves it, by a high jump or a long fall, is followed
  again.

## Why the gap is rounded

A player that runs at 2.5 pixels per tick is drawn at 2, then 3, then 2 pixels further. A smoothed camera is between
two pixels; rounded to the pixel, its view jumps by 2 or 3 pixels at other ticks than the player: on the screen the
player goes forward by 0, 1, 0, 1… and sometimes back by a pixel. It trembles, a common complaint about smoothed
cameras in pixel art.

The engine rounds the *gap* instead: the distance between where the camera wants to be and where it is, rounded to
the pixel of the screen. While the target goes forward, this gap never goes back against its movement while the exact
gap stays within a pixel of it. A target on whole pixels never goes back by a pixel on the screen, and once it stops,
the camera is exactly where it wants to be, still.

## Tune it while the game runs

Its settings are [tweakable values](tweak-values.md) of the group `follow_camera`:

| Command | Effect |
|---|---|
| `tweak list follow_camera` | `smoothing`, `dead_zone`, `offset`, `lookahead`, `vertical_lock`, `bounds`… |
| `tweak set follow_camera.smoothing 0.3 0.3` | another smoothing, used at the next tick |
| `tweak set follow_camera.bounds false` | the bounds you gave are ignored |
| `?camera <name>` | the object `follow`: point aimed, goal, center, gap in pixels, settings, bounds |

Your setters give the defaults; `tweaks.txt` cites the line that calls them. The command `camera` finds a camera
registered by the view of the targeted window (`registerCamera(camera, "follow")`; `main2D` is the `camera2D()` of a
scene or of a `WindowView`, unless you register it under another name). Draw the dead zone, the bounds and the goal
with [[api:FollowCamera2DComponent#setDebugDrawEnabled|setDebugDrawEnabled(true)]] and `follow.debugDraw(debugDraw())`
in the `postUpdate` of your scene, after `super.postUpdate()`.

## Test your camera without a window

[[api:TestCameras]], from the test kit, gives a camera of the size of your game's screen and of its scale mode,
without window nor engine: step your world, follow, and check where the target is on the screen, at each tick.

[[example:PlatformerCameraTest#test]]

## See also

- [Pixel-perfect display](pixel-perfect-display.md): the scale mode and the view rounded to the pixel.
- [Arcade physics](arcade-physics.md): the bodies the camera follows.
- [Test your game](../getting-started/test-your-game.md): the test kit.
