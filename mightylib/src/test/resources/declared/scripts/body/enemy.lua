-- An enemy declared in Lua: its body, its category, what blocks it
local Enemy = {}

Enemy.components = { body = { categories = { "enemy" }, collidesWith = { "solid" }, gravity = 0 } }

function Enemy:walk(dx)
    return self.body:move(dx, 0)
end

function Enemy:test(name)
    return self.body:inCategory(name), self.body:collidesWith(name)
end

function Enemy:see(name, on)
    self.body:setMask(name, on)
end

function Enemy:be(name, on)
    self.body:setCategory(name, on)
end

-- Back and forth, as a patrol at each tick
function Enemy:patrol(count)
    local seen = false
    for i = 1, count do
        local x, y, blocked = self.body:move(i % 2 == 0 and 1 or -1, 0)
        seen = self.body:collidesWith("solid")
    end
    return seen
end

return Enemy
