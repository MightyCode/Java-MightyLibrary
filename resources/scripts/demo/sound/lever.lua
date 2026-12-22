-- The lever of the room of sounds of Sound2D, pulled by a key of the scene (toggle): a click heard from where it is,
-- and its state sent to the machine of its property Machine.
local Lever = {}

function Lever:init()
    self.on = false
end

-- The new state of the lever
function Lever:toggle()
    self.on = not self.on
    self:playSound("selectwav", 0.5, self.on and 1.2 or 0.9)
    self:send("Machine", "power", self.on)
    return self.on
end

return Lever
