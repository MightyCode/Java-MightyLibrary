-- A crate of GameTime2D: jumps at each wait, in the time of its world (it stops in a pause and a freeze, and waits
-- longer at half speed; the steps of the physics are fixed, so it jumps as high at every speed)
local Jumper = {}

Jumper.components = {
    body = {},
}

function Jumper:init()
    self:after(1, "jump")
end

function Jumper:jump()
    if self.body:isOnGround() then
        self.body:setVelocity(0, -14)
    end
    self:after(1.5, "jump")
end

return Jumper
