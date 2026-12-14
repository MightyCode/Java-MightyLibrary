-- An effect refused before anything is made (ScriptSpawnTest)
local Effecter = {}

function Effecter:unknownSet()
    self:effect("nope", "burst", 0, 0)
end

return Effecter
