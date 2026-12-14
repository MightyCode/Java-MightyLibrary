-- The actor of LuaApi2D: runs on the actions of the demo (J L, I to jump), its body and its sprite as sub-objects,
-- its speed a method of the demo on its class (LuaApiActor)
local Actor = {}

local LEFT, RIGHT, JUMP = "demo:actor_left", "demo:actor_right", "demo:actor_jump"
local JUMP_SPEED = 13

function Actor.update(self, dt)
    local direction = 0
    if input.held(LEFT) then
        direction = direction - 1
    end
    if input.held(RIGHT) then
        direction = direction + 1
    end
    local _, vy = self.body:velocity()
    if input.pressed(JUMP) and self.body:isOnGround() then
        vy = -JUMP_SPEED
    end
    self.body:setVelocity(direction * self:speed(), vy)
    if direction ~= 0 then
        self.sprite:setFlipX(direction < 0)
    end
end

return Actor
