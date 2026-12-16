-- An ember a torch creates (self:spawn): it rises by the speed of its props, then removes itself
local Ember = {}

Ember.components = {
    animation = { set = "torch", clip = "ember" },
}

function Ember:init()
    self.left = 0.5
    self.from = self.torch:name()
end

function Ember:update(dt)
    self:moveBy(0, -self.props.rise * dt)
    self.left = self.left - dt
    if self.left <= 0 then
        self:destroy()
    end
end

return Ember
