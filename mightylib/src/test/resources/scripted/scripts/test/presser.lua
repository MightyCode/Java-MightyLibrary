-- Calls the callbacks of the game on another entity, as a player calls onInteract of what it reaches
-- (ScriptComponentTest): a callback defined is a function of its table, one declared but not defined is nil
local Presser = {}

function Presser:press(target)
    local felt = target:onPoke(5)
    return felt, target.onTap == nil, target.onPoke ~= nil
end

return Presser
