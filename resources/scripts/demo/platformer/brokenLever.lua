-- A broken lever of LuaPlatformer2D, made by the command demo:brokenlever of the player (never in the map: a run
-- of the room sees no error). Pulled, it fails at its next update: its script is disabled (the error is logged
-- with its line and the entity), the entity stays and the room goes on.
local Broken = {}

Broken.components = {
    animation = { set = "demoLever", clip = "off" },
}

function Broken:onInteract(who)
    self.pulled = true
    return true
end

function Broken:update(dt)
    if self.pulled then
        -- self.wires was never set: an error at this line
        self:send("Door", "power", self.wires.color)
    end
end

return Broken
