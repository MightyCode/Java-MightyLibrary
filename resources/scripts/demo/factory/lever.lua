-- The lever of the factory of LuaScripts2D, pulled by a key of the scene (toggle): it opens and closes the two leaves of
-- its properties Left and Right
local Lever = {}

Lever.components = {
    animation = { set = "factoryTiles", clip = "off" },
}

function Lever:toggle()
    self.on = not self.on
    self.animation:play(self.on and "on" or "off")
    self:send("Left", "power", self.on)
    self:send("Right", "power", self.on)
end

return Lever
