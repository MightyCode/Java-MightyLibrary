-- The training dummy of Combat2D: its boxes are those of its frames (demoDummy.anim: hurt in every frame, hit in the
-- strike of the clip attack); turned to the left, the direction of its jab is flipped with its frames
local Dummy = {}

local EVERY = 1.5

Dummy.components = {
    animation = { set = "demoDummy", clip = "idle" },
    hurtbox = { frame = "hurt", categories = { "prop" }, knockbackScale = 0, invincibleTime = 0.3 },
    hitbox = { frame = "hit", mask = { "actor" }, attack = "jab", direction = { 1, 0 }, knockback = 8, lift = 4,
               knockbackTime = 0.25 },
}

function Dummy:init()
    self.taken = 0
    self.animation:setFlipX(true)
    self:after(EVERY, "jab")
end

function Dummy:jab()
    self.animation:play("attack", true)
    self:after(EVERY, "jab")
end

function Dummy:onAnimationEnd(clip)
    if clip == "attack" then
        self.animation:play("idle")
    end
end

function Dummy:onHit(attacker, damage)
    self.taken = self.taken + damage
end

function Dummy:stats()
    return self.taken
end

return Dummy
