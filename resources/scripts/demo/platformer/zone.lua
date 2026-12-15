-- The zone of LuaPlatformer2D, behind the gate: counts the entities whose box overlaps it (itself left out) into its
-- counter, a component of the demo it declares; the table of the result is kept, filled again at each tick
local Zone = {}

Zone.components = {
    counter = {},
}

local found = {}

function Zone:update(dt)
    local inside = entities.findIn(self:x(), self:y(), self:width(), self:height(), found)
    self.counter:set(#inside - 1)
end

return Zone
