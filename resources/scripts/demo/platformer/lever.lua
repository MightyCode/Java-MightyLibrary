-- The lever of LuaPlatformer2D, the form a game copies. The player pulls it (onInteract, a callback of the demo) or
-- strikes it (onHit); it sends its state to the door of its property Door. Kind "toggle" goes on and off, Kind "once"
-- stays on. With the property Saved its state is kept (self.saved) and found again without reactivation: init poses
-- it, no animation, sound, effect nor signal.
local Lever = {}
local T = tweaks.declare {
    cooldown = { 0.3, min = 0, max = 2, step = 0.05, description = "Seconds before the lever moves again" },
}

Lever.components = {
    animation = { set = "demoLever", clip = "off" },
    -- In the category prop: the sword of the player hits it, the enemy does not
    hurtbox = { categories = { "prop" } },
}

-- Links resolved, no signal sent from here
function Lever:init()
    self.on = self.props.Saved and self.saved.on or false
    self.animation:show(self.on and "on" or "off")
end

-- True when the lever moved
function Lever:toggle()
    if self.resting or (self.props.Kind == "once" and self.on) then
        return false
    end
    self.on = not self.on
    self.animation:play(self.on and "switch_on" or "switch_off")
    self:playSound("chime")
    self:send("Door", "power", self.on)
    if self.props.Saved then
        self.saved.on = self.on
    end
    -- One move per pull: a strike and a pull in the same instant move it once
    self.resting = true
    self:after(T.cooldown, "rest")
    return true
end

function Lever:rest()
    self.resting = false
end

function Lever:onInteract(who)
    return self:toggle()
end

function Lever:onHit(attacker, damage, attack, dx, dy)
    self:toggle()
end

-- The spark at the point of the frame that sends the event
function Lever:onAnimationEvent(name, frame)
    if name == "spark" then
        local x, y = self.animation:point("spark")
        if x ~= nil then
            entities.effect("demoSpark", "burst", x, y)
        end
    end
end

function Lever:onAnimationEnd(clip)
    if clip == "switch_on" then
        self.animation:show("on")
    elseif clip == "switch_off" then
        self.animation:show("off")
    end
end

function Lever:isOn()
    return self.on
end

return Lever
