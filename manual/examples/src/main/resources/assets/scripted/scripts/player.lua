-- scripts/player.lua: the hand of the player. Its key pressed, it uses what it reaches: a script calls another one,
-- the first entity in reach that answers onInteract.
local Player = {}

-- How far the player reaches, units
local REACH = 0.5
-- The table of the results, kept: nothing allocated per use
local found = {}

-- The action of the game, by its full identifier
function Player:update(dt)
    if input.pressed("scripted:use") then
        self:use()
    end
end

-- The first entity in reach that answers onInteract; the game may call it too
function Player:use()
    local near = entities.findIn(self:x() - REACH, self:y(), self:width() + 2 * REACH, self:height(), found)
    for index = 1, #near do
        local other = near[index]
        if other ~= self and other.onInteract ~= nil and other:onInteract(self) then
            return true
        end
    end
    return false
end

return Player
