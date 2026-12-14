-- A sprinkler that slides back and forth along a row. Its speed and its range are tweaks of the debug tools; save a
-- new version of this file while the game runs and every sprinkler runs it from its next update
local T = tweaks.declare {
    speed = { 2, min = 0, max = 10, step = 0.5, description = "Units per second" },
    range = { 6, int = true, min = 1, max = 20, description = "How far it goes, units" },
}

local Sprinkler = {}

function Sprinkler:init()
    self.dir = 1
    self.start = self:x()
end

function Sprinkler:update(dt)
    self:moveBy(self.dir * T.speed * dt, 0)
    local offset = self:x() - self.start
    if (offset > T.range and self.dir > 0) or (offset < 0 and self.dir < 0) then
        self.dir = -self.dir
    end
end

-- Called once for each sprinkler after a new version of the file: its fields are kept, init does not run again
function Sprinkler:onReload()
    log.info("sprinkler reloaded at x = " .. self:x())
end

return Sprinkler
