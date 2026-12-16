-- A thief that walks back and forth: its body is declared here, in the category enemy, stopped by the solids only
local Thief = {}

Thief.components = {
    body = { categories = { "enemy" }, collidesWith = { "solid" } },
}

local SPEED = 4

function Thief.init(self)
    self.direction = 1
end

function Thief.update(self, dt)
    -- Moved now; blocked when a wall stops it
    local _, _, blocked = self.body:move(self.direction * SPEED * dt, 0)
    if blocked then
        self.direction = -self.direction
    end
end

return Thief
