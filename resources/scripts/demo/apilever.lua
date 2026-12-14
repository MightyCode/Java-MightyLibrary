-- The lever of LuaApi2D: the actor interacts with it (onInteract, a callback declared by the demo); it plays a sound,
-- writes a line of the log and toggles the door it finds by its name
local Lever = {}

function Lever.init(self)
    self.on = false
end

function Lever.onInteract(self, who)
    self.on = not self.on
    if self.on then
        self.sprite:setColor(1, 0.85, 0.25)
    else
        self.sprite:setColor(0.45, 0.5, 0.65)
    end
    sound.play("chime", "noise")
    log.info(self.on and "the lever is on" or "the lever is off")
    local door = entities.find("door")
    if door ~= nil then
        door:toggle()
    end
    return true
end

return Lever
