-- A light whose pattern is a clip of a set, played and changed by the script
local Torch = {}
Torch.components = { light = { radius = 2, set = "torch", clip = "flicker", speed = 2, enabled = false } }

function Torch:play(clip, restart)
    self.light:play(clip, restart)
    return self.light:clip()
end

function Torch:show(clip, frame)
    self.light:show(clip, frame)
end

function Torch:speed(speed)
    self.light:setSpeed(speed)
    return self.light:speed()
end

function Torch:setTexture()
    self.light:setTexture("halo")
end

return Torch
