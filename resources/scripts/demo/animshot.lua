-- A shot of the turret of LuaAnimations2D, created by self:spawn: it flies by the speed of its props, then ends in a
-- spark (self:effect) and removes itself
local Shot = {}

Shot.components = {
    animation = { set = "demoTurret", clip = "fly" },
}

function Shot:init()
    self.left = self.props.range
    self.madeBy = self.owner ~= nil and self.owner:name() or "nobody"
end

function Shot:update(dt)
    local step = self.props.speed * dt
    self:moveBy(step, 0)
    self.left = self.left - step
    if self.left <= 0 then
        self:effect("demoSpark", "burst", 0.75, 0.5)
        self:destroy()
    end
end

return Shot
