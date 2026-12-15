-- The turret of LuaPlatformer2D, on the left wall: at each wait it creates a shot (self:spawn) at its muzzle and tells
-- it who made it before the init of the shot; the script of the shot is loaded because its name is written here. The
-- debug tools show its period, a monitor of its shots and a button that stops or starts it (tweak window).
local Turret = {}

local T = tweaks.declare {
    period = { 1.2, min = 0.2, max = 5, step = 0.1, description = "Seconds between two shots" },
}

-- Shared by the turrets of the script, read by the debug tools
local fired = 0
local stopped = false
tweaks.watch("shots", function() return fired end)
tweaks.button("stop", function() stopped = not stopped end)

Turret.components = {
    animation = { set = "demoTurret", clip = "idle" },
}

function Turret:init()
    self:after(T.period, "fire")
end

function Turret:fire()
    if not stopped then
        local shot = self:spawn("demo/platformer/shot", 1, 0, { speed = 6, range = 9 })
        -- A field written before its init: its methods wait for its entry in the world
        shot.owner = self
        fired = fired + 1
    end
    self:after(T.period, "fire")
end

return Turret
