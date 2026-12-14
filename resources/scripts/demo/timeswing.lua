-- A block of GameTime2D that swings in its update: dt is the delta of the clock of its world (scaled, never 0: in a
-- pause or a freeze, the update is not called)
local Swing = {}

function Swing:init()
    self.t = 0
    self.originX = self:x()
end

function Swing:update(dt)
    self.t = self.t + dt
    self:setPosition(self.originX + math.sin(self.t * 2) * 3, self:y())
end

return Swing
