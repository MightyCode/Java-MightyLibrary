-- A lever struck by a hit: it publishes it
local Lever = {}

Lever.components = { hurtbox = {} }

function Lever:onHit(attacker, damage, attack)
    self:publish("struck", attack)
end

return Lever
