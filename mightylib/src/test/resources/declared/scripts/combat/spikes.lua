-- Damage on contact: hits again as soon as it can
local Spikes = {}

Spikes.components = { hitbox = { repeats = true, damage = 2, attack = "spikes", mask = { "enemy" } } }

function Spikes:stop()
    self.hitbox:deactivate()
end

return Spikes
