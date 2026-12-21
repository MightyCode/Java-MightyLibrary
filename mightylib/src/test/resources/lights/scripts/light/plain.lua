-- Only the radius required: every other field by default
local Plain = {}
Plain.components = { light = { radius = 2 } }

function Plain:read()
    local x, y = self.light:offset()
    return self.light:isEnabled(), self.light:color(), self.light:intensity(), self.light:air(),
        self.light:width(), self.light:height(), x, y, self.light:rotation(), self.light:falloff(),
        self.light:castsShadows(), self.light:shadowDepth(), self.light:texture()
end

return Plain
