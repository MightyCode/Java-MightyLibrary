-- Creates entities of a script (ScriptSpawnTest): relative to itself with props, absolute without
local Spawner = {}

function Spawner:update(dt)
    if self.made ~= nil then
        return
    end
    self.made = self:spawn("spawn/shot", 4, 2, { speed = 3, owner = self, layer = 5, width = 2, height = 1 })
    self.made.tag = "fresh"
    self.absolute = entities.spawn("spawn/shot", 100, 50)
end

function Spawner:missing()
    self:spawn("spawn/nothere", 0, 0)
end

function Spawner:nested()
    self:spawn("spawn/shot", 0, 0, { inner = { 1 } })
end

-- Made outside of a pass: it waits for the end of the next update
function Spawner:makeOne()
    self.pending = self:spawn("spawn/shot", 0, 0)
end

function Spawner:badDepth()
    self:spawn("spawn/shot", 0, 0, { depth = 0 / 0 })
end

function Spawner:badLayer()
    self:spawn("spawn/shot", 0, 0, { layer = 1.5 })
end

function Spawner:farLayer()
    self:spawn("spawn/shot", 0, 0, { layer = 1 << 40 })
end

function Spawner:badWidth()
    self:spawn("spawn/shot", 0, 0, { width = -1 })
end

function Spawner:badPosition()
    entities.spawn("spawn/shot", 0 / 0, 0)
end

return Spawner
