-- scripts/lever.lua: a lever. The game calls pull(self); the lever sends "power" along the link "target" of its
-- object. Kind "toggle" switches each time, Kind "once" stays on.
local Lever = {}

-- Shared by every lever: constants only (the state of a lever goes in self)
local POWER = "power"

-- Every entity of the map is in the world: read what this lever remembers
function Lever.init(self)
    self.on = self.saved.on or false
end

-- Called by the game; true when the lever moved
function Lever.pull(self)
    if self.props.Kind == "once" and self.on then
        return false
    end
    self.on = not self.on
    self.saved.on = self.on
    self:send("target", POWER, self.on)
    return true
end

return Lever
