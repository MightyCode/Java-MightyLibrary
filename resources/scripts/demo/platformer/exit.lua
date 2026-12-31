-- The exit of LuaPlatformer2D: the player entering its zone publishes the topic exit, which the level follows (Java):
-- it takes the room out of the world and makes it again from its map, as a game leaves a room and comes back.
local Exit = {}

Exit.components = {
    zone = {},
}

function Exit:onZoneEnter(other)
    if other:name() == "player" then
        self:publish("exit", true)
    end
end

return Exit
