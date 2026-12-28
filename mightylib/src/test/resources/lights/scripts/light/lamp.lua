-- Every field of the light of the engine but its set, changed and read back by the script
local Lamp = {}
Lamp.components = {
    light = {
        size = { 3, 2 }, offset = { 1, 0.5 }, color = "#ffcc88", intensity = 1.5, air = 0.25, enabled = false,
        shadows = true, shadowDepth = 4, occluderLight = "lit", shadowEdge = "smooth", falloff = 1,
        rotation = 90, texture = "halo", source = { 1, 0.5 },
    },
}

function Lamp:read()
    local x, y = self.light:offset()
    return self.light:isEnabled(), self.light:color(), self.light:intensity(), self.light:air(),
        self.light:width(), self.light:height(), x, y, self.light:rotation(), self.light:falloff(),
        self.light:castsShadows(), self.light:shadowDepth(), self.light:texture()
end

function Lamp:change()
    self.light:setEnabled(true)
    self.light:setColor("#0a80FF")
    self.light:setIntensity(2)
    self.light:setAir(0)
    self.light:setRadius(1.5)
    self.light:centerOnEntity()
    self.light:setRotation(-45)
    self.light:setFalloff(0)
    self.light:setShadows(false)
    self.light:setShadowDepth()
    self.light:setTexture(nil)
end

function Lamp:recolor(color)
    self.light:setColor(color)
end

function Lamp:dim(intensity)
    self.light:setIntensity(intensity)
end

function Lamp:move(x, y)
    self.light:setOffset(x, y)
end

function Lamp:turn(degrees)
    self.light:setRotation(degrees)
end

function Lamp:shape(width, height)
    self.light:setSource(width, height)
end

function Lamp:source()
    return self.light:source()
end

function Lamp:deepen(depth)
    self.light:setShadowDepth(depth)
end

function Lamp:look()
    return self.light:occluderLight()
end

function Lamp:relook(look)
    self.light:setOccluderLight(look)
end

function Lamp:edge()
    return self.light:shadowEdge()
end

function Lamp:reedge(edge)
    self.light:setShadowEdge(edge)
end

function Lamp:play()
    self.light:play("flicker")
end

return Lamp
