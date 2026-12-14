-- The zone of LuaApi2D: counts the entities whose box overlaps it (itself left out) into its counter, a component of
-- the demo; the table of the result is kept, filled again at each tick
local Zone = {}

local found = {}

function Zone.update(self, dt)
    local inside = entities.findIn(self:x(), self:y(), self:width(), self:height(), found)
    self.counter:set(#inside - 1)
end

return Zone
