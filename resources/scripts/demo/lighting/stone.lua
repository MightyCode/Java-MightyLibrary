-- A stone that carries a cutout zone of the world (seen with the command cutout show) whose radius breathes, and a
-- dim blue light turned slowly (degrees)
local Stone = {}

Stone.components = {
    cutout = { radius = 20 },
    light = { size = { 60, 30 }, color = "#80c0ff", intensity = 0.9, rotation = 0 },
}

function Stone:update(dt)
    self.time = (self.time or 0) + dt
    self.cutout:setRadius(16 + 8 * math.sin(self.time * 2))
    self.light:setRotation((self.light:rotation() + 30 * dt) % 360)
end

return Stone
