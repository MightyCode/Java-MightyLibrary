-- A leaf of the sliding door of LuaScripts2D: opened by the lever (signal power), it goes by its property Travel, to the
-- left or to the right, into the wall beside it, where its tiles are cut. Always active on its way only: it arrives
-- even when the camera has left.
local SPEED = 48

local Door = {}

Door.components = {
    tiles = { set = "factoryTiles", tiles = { 5, 6, 7 }, borders = { 1, 0, 1, 0 } },
}

function Door:init()
    self.closed = self:x()
    if self.props.Travel < 0 then
        self.tiles:cutTo(self.closed, nil, nil, nil)
    else
        self.tiles:cutTo(nil, nil, self.closed + self:width(), nil)
    end
end

function Door:onSignal(name, value)
    if name == "power" then
        self.target = self.closed + (value and self.props.Travel or 0)
        self:setAlwaysActive(true)
    end
end

function Door:update(seconds)
    if not self.target then return end
    local left = self.target - self:x()
    local step = SPEED * seconds
    if math.abs(left) <= step then
        self:setPosition(self.target, self:y())
        self.target = nil
        self:setAlwaysActive(false)
    else
        self:setPosition(self:x() + (left > 0 and step or -step), self:y())
    end
end

return Door
