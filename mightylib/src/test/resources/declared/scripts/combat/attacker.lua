-- An attacker declared by a function of its properties: its hitbox at its right, what it hit last
local Attacker = {}

Attacker.components = function(props)
    return {
        hitbox = { box = { 8, 0, 8, 8 }, damage = props.damage or 1, attack = "light", direction = { 2, 0 },
                   knockback = 50, lift = 10, knockbackTime = 0.25, active = false },
    }
end

function Attacker:onHitLanded(target, damage, attack, dx, dy)
    self.landed = (self.landed or 0) + 1
    self.target = target:name()
end

function Attacker:strike()
    self.hitbox:deactivate()
    self.hitbox:activate()
end

function Attacker:retune(damage, attack)
    self.hitbox:setDamage(damage)
    self.hitbox:setAttack(attack)
    self.hitbox:setDirection(0, -1)
end

function Attacker:pushHarder(speed, lift, time)
    self.hitbox:setKnockback(speed, lift, time)
end

function Attacker:place(x, y, width, height)
    self.hitbox:setBox(x, y, width, height)
end

function Attacker:last()
    return self.landed or 0, self.target, self.hitbox:isActive()
end

return Attacker
