-- The turret of LuaAnimations2D: at each wait it creates a shot (self:spawn) at its muzzle and tells it who made it
-- before the init of the shot; the script of the shot is loaded because its name is written here
local Turret = {}

local PERIOD = 1.2

Turret.components = {
    animation = { set = "demoTurret", clip = "idle" },
}

function Turret:init()
    self.fired = 0
    self:after(PERIOD, "fire")
end

function Turret:fire()
    local shot = self:spawn("demo/animshot", 1, 0, { speed = 6, range = 9 })
    -- A field written before its init: its methods wait for its entry in the world
    shot.owner = self
    self.fired = self.fired + 1
    self:after(PERIOD, "fire")
end

function Turret:count()
    return self.fired
end

return Turret
