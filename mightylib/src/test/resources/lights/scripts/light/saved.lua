-- A torch declared out, lit and posed from its saved state by init (a state restored)
local Torch = {}
Torch.components = { light = { radius = 2, set = "torch", clip = "flicker", enabled = false } }

function Torch:init()
    if self.saved.lit then
        self.light:setEnabled(true)
        self.light:show("out", self.saved.frame)
    end
end

return Torch
