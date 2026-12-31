-- The zone of LuaPlatformer2D, behind the gate: counts the bodies in it (the player, the crate, the enemy, which has a
-- category of its own) into its counter, a component of the demo it declares. The zone keeps the count: right after a
-- reload, and for a body that disappeared in it
local Zone = {}

Zone.components = {
    counter = {},
    zone = { detects = { "actor", "enemy" } },
}

function Zone:init()
    self.counter:set(self.zone:count())
end

function Zone:onZoneEnter(other)
    self.counter:set(self.zone:count())
end

function Zone:onZoneExit(other)
    self.counter:set(self.zone:count())
end

return Zone
