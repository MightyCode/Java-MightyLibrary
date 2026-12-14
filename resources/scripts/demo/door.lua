-- A door of the scene LuaEntities2D: the signal "power" opens or closes it; it slides up while open, down while
-- closed (update). Open or not, it is in self.saved: a door found again is placed at once.
local Door = {}

-- Units per second (tiles: the map has 16 pixels per unit)
local SPEED = 6

function Door.init(self)
    self.closedY = self:y()
    self.open = self.saved.open or false
    if self.open then
        self:setPosition(self:x(), self.closedY - self:height())
    end
end

function Door.onSignal(self, name, value)
    if name == "power" then
        self.open = value
        self.saved.open = value
    end
end

function Door.update(self, dt)
    local y = self:y()
    local target = self.open and self.closedY - self:height() or self.closedY
    if y > target then
        self:setPosition(self:x(), math.max(target, y - SPEED * dt))
    elseif y < target then
        self:setPosition(self:x(), math.min(target, y + SPEED * dt))
    end
end

return Door
