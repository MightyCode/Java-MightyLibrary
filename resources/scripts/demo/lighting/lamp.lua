-- A lamp with shadows, lit by the lever (signal power). Its state is kept (self.saved): init lights it again when
-- the room is entered again, before the first light image.
local Lamp = {}

Lamp.components = {
    light = { radius = 150, color = "#ffd9a0", intensity = 1.5, air = 0.2, shadows = true, enabled = false },
}

function Lamp:init()
    self.light:setEnabled(self.saved.lit or false)
end

function Lamp:onSignal(name, value)
    if name == "power" then
        self.light:setEnabled(value)
        self.saved.lit = value
    end
end

return Lamp
