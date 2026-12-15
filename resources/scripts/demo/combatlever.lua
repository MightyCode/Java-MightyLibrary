-- The lever of Combat2D: a hit switches it (its hurtbox in the category prop, which the enemy does not hit) and it
-- publishes the topic gate that the door follows
local Lever = {}

Lever.components = {
    hurtbox = { categories = { "prop" } },
}

function Lever:init()
    self.on = false
end

function Lever:onHit(attacker, damage, attack)
    self.on = not self.on
    self:publish("gate", self.on)
    if self.sprite then
        self.sprite:setColor(self.on and 0.35 or 0.95, self.on and 0.9 or 0.55, 0.3)
    end
end

function Lever:isOn()
    return self.on
end

return Lever
