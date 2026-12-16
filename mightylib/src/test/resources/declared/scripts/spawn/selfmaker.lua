-- Creates an entity of itself in its init (ScriptSpawnTest): one more per update, never an update that does not end
local SelfMaker = {}

function SelfMaker:init()
    self:spawn("spawn/selfmaker", 1, 0)
end

return SelfMaker
