local Lamp = {}

Lamp.components = {
    particles = { effect = "smoke", offset = { 4, 0 } },
}

-- Struck by the game
function Lamp:strike()
    self:burst("chips", self:width() / 2, 0, { velocityY = -40 })
    self.particles:stop()
end

return Lamp
