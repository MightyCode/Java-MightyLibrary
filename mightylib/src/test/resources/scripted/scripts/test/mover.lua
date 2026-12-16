-- Moves its entity at each tick, reading its fields (ScriptComponentTest: no allocation)
local Mover = {}

function Mover.init(self)
    self.speed = 2
end

function Mover.update(self, dt)
    local x = self:x()
    self:setPosition(x + self.speed * dt, self:y())
end

return Mover
