-- A ghost of LuaApi2D declared in Lua: its mask sees nothing, so it floats through the walls and the door closed,
-- back and forth between two places of the room
local Ghost = {}

local SPEED = 2
local LEFT, RIGHT = 5, 25

Ghost.components = {
    body = { collidesWith = {}, gravity = 0 },
}

function Ghost.init(self)
    self.direction = 1
end

function Ghost.update(self, dt)
    local x = self.body:move(self.direction * SPEED * dt, 0)
    if x > RIGHT then
        self.direction = -1
    elseif x < LEFT then
        self.direction = 1
    end
end

return Ghost
