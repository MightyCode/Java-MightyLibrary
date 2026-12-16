-- scripts/lever.lua: a lever. The player pulls it (onInteract, a callback of the game); it sends its state along the
-- link Door of its object. Kind "toggle" switches each time, Kind "once" stays on. With Saved, its state is kept and
-- found again without reactivation: init poses it, no animation nor signal.
local Lever = {}

-- Shared by every lever: constants only (the state of a lever goes in self)
local POWER = "power"

Lever.components = {
    animation = { set = "lever", clip = "off" },
}

-- Every entity of the map is in the world and its links are resolved; no signal from here
function Lever:init()
    self.on = self.props.Saved and self.saved.on or false
    self.animation:show(self.on and "on" or "off")
end

-- True when the lever moved
function Lever:onInteract(who)
    if self.props.Kind == "once" and self.on then
        return false
    end
    self.on = not self.on
    self.animation:play(self.on and "switch_on" or "switch_off")
    self:send("Door", POWER, self.on)
    if self.props.Saved then
        self.saved.on = self.on
    end
    return true
end

function Lever:onAnimationEnd(clip)
    self.animation:show(self.on and "on" or "off")
end

return Lever
