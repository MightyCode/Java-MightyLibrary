-- A torch written only in Lua: its animation is declared, a signal lights it, a flash appears at a point of the
-- frame that sends an event, and once it burns it spits an ember every second
local Torch = {}

Torch.components = {
    animation = { set = "torch", clip = "out" },
}

function Torch:init()
    if self.props.lit then
        -- As it was left: the clip posed, without its events
        self.animation:show("burning")
        self:after(1, "spit")
    end
end

function Torch:onSignal(name)
    if name == "light" then
        self.animation:play("catch")
    end
end

function Torch:onAnimationEvent(name, frame)
    if name == "flash" then
        local x, y = self.animation:point("flame")
        entities.effect("torch", "flash", x, y)
    end
end

function Torch:onAnimationEnd(clip)
    if clip == "catch" then
        self.animation:play("burning")
        self:after(1, "spit")
    end
end

function Torch:spit()
    local ember = self:spawn("ember", 0, -0.5, { rise = 2 })
    -- Its table at once: a field its init reads
    ember.torch = self
    self:after(1, "spit")
end

return Torch
