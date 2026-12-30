-- The sprite of the real export of Aseprite read by the tests (AsepriteAnimationReaderTest, files lantern of
-- mightylib/src/test/resources/aseprite). A script of Aseprite, not of the engine: it builds the sprite, the command
-- line of Aseprite then exports it as the engine asks. From the root of the repository:
--   aseprite -b --script-param out=<folder>/lantern.aseprite --script tools/aseprite_lantern.lua
--   cd mightylib/src/test/resources/aseprite/animations
--   aseprite -b <folder>/lantern.aseprite --sheet ../textures/lantern.png --data lantern.aseprite.json
--       --format json-array --list-tags --list-slices --list-layers
-- What a script cannot write is not in it: a slice with a key on several frames is only made in the editor.
local SIZE = 16
local sprite = Sprite(SIZE, SIZE, ColorMode.RGB)
for _ = 2, 6 do
    sprite:newEmptyFrame()
end

-- A lantern which swings: a post, and a light whose place and color change with the frame
local body = sprite.layers[1]
body.name = "body"
local durations = { 0.1, 0.15, 0.08, 0.08, 0.2, 0.12 }
for number, frame in ipairs(sprite.frames) do
    frame.duration = durations[number]
    local image = Image(SIZE, SIZE, ColorMode.RGB)
    for y = 4, 15 do
        image:drawPixel(7, y, app.pixelColor.rgba(70, 50, 40, 255))
        image:drawPixel(8, y, app.pixelColor.rgba(90, 65, 50, 255))
    end
    local left = 3 + number
    for y = 1, 4 do
        for x = left, left + 3 do
            image:drawPixel(x, y, app.pixelColor.rgba(255, 150 + 15 * number, 40, 255))
        end
    end
    sprite:newCel(body, frame, image, Point(0, 0))
end

-- The events of a frame: the user data of its cel in the layer events
local events = sprite:newLayer()
events.name = "events"
sprite:newCel(events, sprite.frames[4], Image(1, 1, ColorMode.RGB), Point(0, 0)).data = "glow, creak"

local function tag(name, from, to, direction, repeats)
    local made = sprite:newTag(from, to)
    made.name = name
    made.aniDir = direction
    if repeats ~= nil then
        made.repeats = repeats
    end
end
tag("still", 1, 2, AniDir.FORWARD)
tag("sway", 3, 5, AniDir.PING_PONG, 2)
tag("settle", 3, 5, AniDir.PING_PONG, 3)
tag("gust", 3, 5, AniDir.PING_PONG_REVERSE, 1)
tag("fall", 1, 6, AniDir.REVERSE, 1)

local origin = sprite:newSlice(Rectangle(4, 0, 8, 16))
origin.name = "origin"
origin.pivot = Point(4, 16)
local flame = sprite:newSlice(Rectangle(9, 2, 1, 1))
flame.name = "flame"
flame.pivot = Point(0, 0)
local glass = sprite:newSlice(Rectangle(3, 1, 10, 4))
glass.name = "glass"

sprite:saveAs(app.params["out"])
