-- An entity that writes down what its animation tells it (AnimationScriptGLTest)
local Animated = {}

function Animated:onAnimationEvent(name, frame)
    self.heard = (self.heard or "") .. name .. " " .. frame .. ";"
end

function Animated:onAnimationEnd(clip)
    self.heard = (self.heard or "") .. "end " .. clip .. ";"
end

function Animated:run()
    self.heard = nil
    self.animation:play("once")
    return self.animation:clip(), self.animation:isFinished()
end

function Animated:pose()
    self.heard = nil
    self.animation:show("once")
    return self.animation:clip(), self.animation:isFinished()
end

function Animated:showFirst()
    self.animation:show("once", 0)
end

function Animated:heardSoFar()
    return self.heard
end

function Animated:corner()
    return self.animation:point("corner")
end

function Animated:bodyBox()
    return self.animation:box("body")
end

function Animated:setShown(visible)
    self.animation:setVisible(visible)
    return self.animation:isVisible()
end

function Animated:playUnknown()
    self.animation:play("jump")
end

function Animated:showTooFar()
    self.animation:show("once", 5)
end

return Animated
