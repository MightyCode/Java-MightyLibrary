-- Jumps off what carries it at its speed
local Rider = {}

Rider.components = { body = { keepsCarrierVelocity = true } }

function Rider:carried()
    return self.body:carrierVelocity()
end

return Rider
