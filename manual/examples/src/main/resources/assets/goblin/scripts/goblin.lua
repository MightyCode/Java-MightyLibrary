-- A goblin that patrols and hurts what it touches: its body, its hurtbox and its hitbox are declared here
local Goblin = {}

Goblin.components = {
    body = { categories = { "enemy" }, collidesWith = { "solid" } },
    -- Hit by the sword of the player (its mask sees "enemy"), invincible for half a second after each hit
    hurtbox = { categories = { "enemy" }, invincibleTime = 0.5, knockbackScale = 1 },
    -- Its contact hurts the actors: it keeps hitting while it overlaps (repeats), and the invincibility of the
    -- player spaces the hits out
    hitbox = { mask = { "actor" }, damage = 1, attack = "contact", repeats = true, knockback = 8, lift = 4,
               knockbackTime = 0.25 },
}

local SPEED = 2

function Goblin.init(self)
    self.direction = -1
    self.life = 3
end

function Goblin.update(self, dt)
    -- The knockback was set once on the body by the hit: do not overwrite it until it is over
    if self.hurtbox:knockbackRemaining() <= 0 then
        local _, vy = self.body:velocity()
        self.body:setVelocity(self.direction * SPEED, vy)
    end
end

function Goblin.onHit(self, attacker, damage, attack, dx, dy)
    self.life = self.life - damage
    -- A hit stop: the game stops for 60 real milliseconds
    time.freeze(0.06)
    if self.life <= 0 then
        self:destroy()
    end
end

function Goblin.onHitLanded(self, target, damage, attack, dx, dy)
    self.landed = (self.landed or 0) + 1
end

return Goblin
