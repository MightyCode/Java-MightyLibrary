-- The lever of the zone scripts of Lighting2D, pulled by a key of the scene (toggle): it lights the lamp of its
-- property Lamp, opens the door of its property Door and lowers the torch of its property Torch. Its state is kept
-- (self.saved) and posed again by init, without signal: the lamp, the door and the torch read their own.
local Lever = {}

Lever.components = {
    animation = { set = "demoLever", clip = "off" },
}

function Lever:init()
    self.on = self.saved.on or false
    self.animation:show(self.on and "on" or "off")
end

-- The new state of the lever
function Lever:toggle()
    self.on = not self.on
    self.saved.on = self.on
    self.animation:play(self.on and "switch_on" or "switch_off")
    self:send("Lamp", "power", self.on)
    self:send("Door", "power", self.on)
    self:send("Torch", "power", self.on)
    return self.on
end

return Lever
