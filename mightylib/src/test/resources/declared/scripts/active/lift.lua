-- A lift that goes to the y a signal gives it, active on its way only
local SPEED = 90

local Lift = {}
Lift.components = { body = { role = "kinematic" } }

function Lift:init()
    self.updates = 0
end

function Lift:onSignal(name, value)
    self.target = value
    self:setAlwaysActive(true)
end

function Lift:update(seconds)
    self.updates = self.updates + 1
    if not self.target then return end
    -- The place of the body: the entity follows it after this update only
    local _, y = self.body:box()
    local left = self.target - y
    if left == 0 then
        self.target = nil
        self:setAlwaysActive(false)
    elseif math.abs(left) <= SPEED * seconds then
        self.body:setVelocity(0, 0)
        self.body:move(0, left)
    else
        self.body:setVelocity(0, left > 0 and SPEED or -SPEED)
    end
end

function Lift:count()
    return self.updates
end

function Lift:slow(scale)
    self:setTimeScale(scale)
    return self:timeScale()
end

function Lift:always()
    return self:isAlwaysActive()
end

return Lift
