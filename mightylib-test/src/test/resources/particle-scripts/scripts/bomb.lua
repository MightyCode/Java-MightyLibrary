-- Plays a particle effect at a point of the world (ParticleScriptTest)
local Bomb = {}

function Bomb:explode()
    entities.burst("spark", 40, 50, { layer = 2, velocityX = 10 })
end

function Bomb:unknown()
    entities.burst("nope", 0, 0)
end

return Bomb
