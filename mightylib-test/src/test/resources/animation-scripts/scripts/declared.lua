-- An entity written only in Lua: its animation declared (AnimationScriptGLTest)
local Declared = {}

Declared.components = {
    animation = { set = "animationScriptTest", clip = "once", offset = { 1, 2 }, flipX = true, speed = 2 },
}

function Declared:init()
    self.firstClip = self.animation:clip()
end

function Declared:seenClip()
    return self.firstClip
end

return Declared
