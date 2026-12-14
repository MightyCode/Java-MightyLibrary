-- Plays a one-shot effect at an offset from itself (AnimationScriptGLTest)
local Effecter = {}

function Effecter:burst()
    self:effect("animationScriptTest", "once", 1, 2)
end

function Effecter:unknownClip()
    self:effect("animationScriptTest", "nope", 0, 0)
end

function Effecter:looping()
    entities.effect("animationScriptTest", "loop", 0, 0)
end

return Effecter
