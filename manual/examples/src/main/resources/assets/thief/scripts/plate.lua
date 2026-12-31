-- A pressure plate: down while the player or an enemy stands on it, whatever their number, and says so to the room
local Plate = {}

Plate.components = {
    -- A strip at the bottom of the entity, noticed by the bodies of these categories only
    zone = { box = { 0, 0.75, 1, 0.25 }, detects = { "player", "enemy" } },
}

function Plate:onZoneEnter(other)
    if self.zone:count() == 1 then
        self:publish("plate", true)
    end
end

function Plate:onZoneExit(other)
    -- Also called for an entity that disappeared on the plate: other is nil then
    if self.zone:count() == 0 then
        self:publish("plate", false)
    end
end

return Plate
