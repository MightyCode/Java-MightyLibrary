-- The pedestal of the stone: whoever interacts with it takes the stone, if they still stand
local Pedestal = {}

function Pedestal.onInteract(self, who)
    -- A component of the game, seen as a sub-object (nil for an entity without one)
    if who.health == nil or who.health:points() <= 0 then
        return false
    end
    -- A method of the game, on the entities of its class only (Player)
    local taken = who:takeStone()
    if taken then
        log.info("the stone is taken")
    end
    return taken
end

return Pedestal
