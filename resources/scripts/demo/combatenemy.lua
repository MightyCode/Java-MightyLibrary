-- The enemy of Combat2D: it patrols between props.left and props.right, hurts the player on contact (a hitbox that
-- repeats, spaced by the invincibility of the player), is knocked back by the hits it takes (the engine sets the
-- velocity of its body once: the patrol waits for the end of the knockback) and blinks while invincible
local Enemy = {}

local SPEED = 2
-- Blinks per second while invincible
local BLINK = 12

Enemy.components = {
    body = { categories = { "enemy" }, collidesWith = { "solid" } },
    hurtbox = { categories = { "enemy" }, invincibleTime = 0.6 },
    hitbox = { repeats = true, attack = "contact", mask = { "actor" }, knockback = 10, lift = 6, knockbackTime = 0.3 },
}

function Enemy:init()
    self.direction = -1
    self.time = 0
    self.taken = 0
    self.landed = 0
end

function Enemy:update(dt)
    self.time = self.time + dt
    if self.hurtbox:knockbackRemaining() <= 0 then
        local x = self:x()
        if x <= self.props.left then
            self.direction = 1
        elseif x >= self.props.right then
            self.direction = -1
        end
        local _, vy = self.body:velocity()
        self.body:setVelocity(self.direction * SPEED, vy)
    end
    -- No sprite in the tests of the level
    if self.sprite then
        self.sprite:setVisible(not self.hurtbox:isInvincible() or math.floor(self.time * BLINK) % 2 == 0)
    end
end

function Enemy:onHit(attacker, damage, attack, dx, dy)
    self.taken = self.taken + damage
end

function Enemy:onHitLanded(target, damage, attack, dx, dy)
    self.landed = self.landed + 1
end

-- The damage taken and the hits given, for the scene and the tests
function Enemy:stats()
    return self.taken, self.landed
end

return Enemy
