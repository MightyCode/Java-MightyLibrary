-- A torch whose light is a flame: the frames of a clip of the set demoFlame, played at the time of the world (still
-- in a pause). The lever lowers it (signal power): kept in self.saved, shown again by init at its first frame
local Torch = {}

Torch.components = {
    light = { size = { 220, 200 }, offset = { 4, -30 }, set = "demoFlame", clip = "flicker", color = "#ff9a40",
              intensity = 2.4, air = 0.35, shadows = true },
}

function Torch:init()
    if self.saved.low then
        self.light:show("low", 0)
    end
end

function Torch:onSignal(name, value)
    if name == "power" then
        self.light:play(value and "low" or "flicker")
        self.saved.low = value
    end
end

return Torch
