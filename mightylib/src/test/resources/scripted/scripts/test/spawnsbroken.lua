-- Creates an entity of a script that failed to load (ScriptSpawnTest)
local SpawnsBroken = {}

function SpawnsBroken:run()
    self:spawn("broken/syntax", 0, 0)
end

return SpawnsBroken
