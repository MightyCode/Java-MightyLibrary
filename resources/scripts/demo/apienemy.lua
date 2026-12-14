-- An enemy of LuaApi2D declared in Lua: its body (category enemy, blocked by the solids only, so it walks through the
-- actor while the actor, which sees the enemies, is blocked by it) patrols by self.body:move and turns back when
-- something stops it: a wall, the door closed, the crate it pushed against them
local Enemy = {}

local SPEED = 3

Enemy.components = {
    body = { categories = { "enemy" }, collidesWith = { "solid" } },
}

function Enemy.init(self)
    self.direction = 1
end

function Enemy.update(self, dt)
    local _, _, blocked = self.body:move(self.direction * SPEED * dt, 0)
    if blocked then
        self.direction = -self.direction
    end
end

return Enemy
