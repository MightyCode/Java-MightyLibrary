-- The orbits of the scene LuaScripts2D: the scene asks the position of each sprite at each tick. The shape of each
-- orbit comes from another script, and Java is told when a sprite starts a new turn (demo.bounce, a function the
-- plugin of the demo registers).
local shapes = require("demo/shapes")

local Orbits = {}

local FULL_TURN = 2 * math.pi
-- The turn each sprite is in
local turns = {}

-- The position of the sprite `index` (from 1) at `time` seconds, in pixels from the center of the orbits
function Orbits.position(index, time)
    local shape = shapes.of(index)
    local angle = time * shape.speed + shape.phase
    local turn = angle // FULL_TURN
    if turns[index] ~= turn then
        -- Not at the first call: the sprite starts in the middle of a turn
        if turns[index] ~= nil then
            demo.bounce(index)
        end
        turns[index] = turn
    end
    return math.cos(angle) * shape.radius, math.sin(angle) * shape.radius * shape.squash
end

return Orbits
