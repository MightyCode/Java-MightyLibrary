-- The shape of each orbit of the scene LuaScripts2D, made once per sprite: required by demo/orbits.
local Shapes = {}

local made = {}

-- The orbit of the sprite `index` (from 1): its radius in pixels, its speed in radians per second, its phase
function Shapes.of(index)
    local shape = made[index]
    if shape == nil then
        shape = {radius = 70 + 45 * index, speed = 2.2 - 0.25 * index, phase = index * 0.9, squash = 0.6}
        made[index] = shape
    end
    return shape
end

return Shapes
