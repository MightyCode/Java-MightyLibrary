-- The player: the sounds of the room are heard from here
local Miller = {}

function Miller:init()
    sound.listen(self)
end

return Miller
