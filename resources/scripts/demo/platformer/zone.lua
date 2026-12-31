-- The zone of LuaPlatformer2D, behind the gate: counts the bodies in it (the player, the crate, the enemy, which has a
-- category of its own) into its counter, a component of the demo it declares. Each entry has one exit, also for a body
-- that disappeared in the zone
local Zone = {}

Zone.components = {
    counter = {},
    zone = { detects = { "actor", "enemy" } },
}

function Zone:init()
    self.inside = 0
end

function Zone:onZoneEnter(other)
    self.inside = self.inside + 1
    self.counter:set(self.inside)
end

function Zone:onZoneExit(other)
    self.inside = self.inside - 1
    self.counter:set(self.inside)
end

return Zone
