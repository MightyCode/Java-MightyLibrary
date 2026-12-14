-- The door of LuaApi2D: open, its body leaves the physics (the actor walks through), it fades, the camera shakes
local Door = {}

function Door.init(self)
    self.open = false
end

function Door.toggle(self)
    self.open = not self.open
    self.body:setSolid(not self.open)
    if self.open then
        self.sprite:setColor(0.6, 0.38, 0.2, 0.25)
        camera.shake(0.3, 0.15)
    else
        self.sprite:setColor(0.6, 0.38, 0.2, 1)
    end
end

function Door.isOpen(self)
    return self.open
end

return Door
