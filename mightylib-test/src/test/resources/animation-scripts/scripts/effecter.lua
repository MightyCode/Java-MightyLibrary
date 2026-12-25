-- Plays a one-shot effect at an offset from itself (AnimationScriptGLTest)
local Effecter = {}

function Effecter:playOnce()
    self:effect("animationScriptTest", "once", 1, 2)
end

function Effecter:unknownClip()
    self:effect("animationScriptTest", "nope", 0, 0)
end

function Effecter:looping()
    entities.effect("animationScriptTest", "loop", 0, 0)
end

-- The options of an effect (EntityWorldEffectTest)
function Effecter:withOptions()
    self:effect("animationScriptTest", "once", 1, 2,
            { scale = 2, flipX = true, layer = 5, depth = 0.5, speed = 2, velocityX = 10, velocityY = -20 })
end

function Effecter:following()
    entities.effect("animationScriptTest", "once", 12, 23, { attachTo = self })
end

function Effecter:unknownOption()
    self:effect("animationScriptTest", "once", 0, 0, { colour = 1 })
end

function Effecter:badSpeed()
    self:effect("animationScriptTest", "once", 0, 0, { speed = 0 })
end

function Effecter:movingAndFollowing()
    self:effect("animationScriptTest", "once", 0, 0, { velocityX = 1, attachTo = self })
end

-- scaleX and scaleY win over scale, whatever the order of the fields (AnimationScriptGLTest)
function Effecter:scales()
    self:effect("animationScriptTest", "once", 0, 0, { scale = 2 })
    self:effect("animationScriptTest", "once", 0, 0, { scale = 2, scaleX = 3 })
    self:effect("animationScriptTest", "once", 0, 0, { scaleY = 4, scale = 2 })
    self:effect("animationScriptTest", "once", 0, 0, { scaleX = 3, scale = 2, scaleY = 4 })
end

return Effecter
