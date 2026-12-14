-- The lever of LuaAnimations2D, written only in Lua: its animation is declared (components.animation), K plays its
-- clip (onInteract), an event of a frame makes a spark at a point of that frame, and the state it is given
-- (self.props.on, kept by the scene) is shown without its animation
local Lever = {}

Lever.components = {
    animation = { set = "demoLever", clip = "off" },
}

function Lever:init()
    self.on = self.props.on == true
    if self.on then
        -- No event, no end: the state as it was left
        self.animation:show("on")
    end
end

function Lever:onInteract(who)
    self.on = not self.on
    self.animation:play(self.on and "switch_on" or "switch_off")
    local door = entities.find("door")
    if door ~= nil then
        door:toggle(self.on)
    end
    return true
end

function Lever:onAnimationEvent(name, frame)
    if name == "spark" then
        local x, y = self.animation:point("spark")
        entities.effect("demoSpark", "burst", x, y)
    end
end

function Lever:onAnimationEnd(clip)
    if clip == "switch_on" then
        self.animation:play("on")
    elseif clip == "switch_off" then
        self.animation:play("off")
    end
end

function Lever:isOn()
    return self.on
end

return Lever
