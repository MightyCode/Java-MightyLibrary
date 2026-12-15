-- The exit of LuaPlatformer2D: the player in its box publishes the topic exit, which the level follows (Java): it
-- takes the room out of the world and makes it again from its map, as a game leaves a room and comes back.
local Exit = {}

-- The table of the results of entities.findIn, kept: nothing allocated per tick
local inside = {}

function Exit:update(dt)
    local found = entities.findIn(self:x(), self:y(), self:width(), self:height(), inside)
    for index = 1, #found do
        if found[index]:name() == "player" then
            self:publish("exit", true)
            return
        end
    end
end

return Exit
