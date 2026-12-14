-- A broken lever of the scene LuaEntities2D: pulled, it fails at its next update. Its script is disabled (the error
-- is logged with its line and the entity), the entity stays and the scene goes on.
local Broken = {}

function Broken.pull(self)
    self.pulled = true
    return true
end

function Broken.update(self, dt)
    if self.pulled then
        self:send("target", "power", self.wires.color)
    end
end

return Broken
