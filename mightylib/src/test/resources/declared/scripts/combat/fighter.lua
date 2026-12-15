-- A fighter declared in Lua: its hurtbox, what it received last
local Fighter = {}

Fighter.components = {
    hurtbox = { categories = { "enemy" }, invincibleTime = 0.5, knockbackScale = 0 },
}

function Fighter:onHit(attacker, damage, attack, dx, dy)
    self.hits = (self.hits or 0) + 1
    self.attacker = attacker and attacker:name() or "none"
    self.damage, self.attack, self.dx, self.dy = damage, attack, dx, dy
end

function Fighter:last()
    return self.hits or 0, self.attacker, self.damage, self.attack, self.dx, self.dy
end

function Fighter:invincible()
    return self.hurtbox:isInvincible(), self.hurtbox:knockbackRemaining()
end

function Fighter:dodge(seconds)
    self.hurtbox:setInvincible(seconds)
end

return Fighter
