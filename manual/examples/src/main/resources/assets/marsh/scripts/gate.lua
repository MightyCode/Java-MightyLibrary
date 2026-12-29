-- A gate raised into the stone above it by the signal "open", lowered by "close"
local SPEED = 3
-- Arrived when this close: the place of a body, in float, may never be exactly the one asked
local ARRIVED = 0.001

local Gate = {}

Gate.components = {
    tiles = { set = "marshTiles", tiles = { 3 } },
    body = { role = "kinematic" },
}

function Gate:init()
    self.closed = self:y()
    -- Nothing of it is drawn above its top when closed: it goes into the stone, wherever the stone ends
    self.tiles:cutTo(nil, self.closed, nil, nil)
end

function Gate:onSignal(name)
    if name ~= "open" and name ~= "close" then return end
    self.target = name == "open" and self.closed - self:height() or self.closed
    -- It arrives even if the camera leaves
    self:setAlwaysActive(true)
end

function Gate:update(seconds)
    if not self.target then return end
    -- Where the body is: the entity follows it after this update only
    local _, y = self.body:box()
    local left = self.target - y
    if math.abs(left) <= SPEED * seconds then
        -- Stopped before it sleeps: the body of an inactive entity keeps its velocity
        self.body:setVelocity(0, 0)
        self.body:move(0, left)
        if math.abs(left) < ARRIVED then
            self.target = nil
            self:setAlwaysActive(false)
        end
    else
        self.body:setVelocity(0, left > 0 and SPEED or -SPEED)
    end
end

return Gate
