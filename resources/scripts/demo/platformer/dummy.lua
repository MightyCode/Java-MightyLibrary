-- The training dummy of LuaPlatformer2D: its boxes are those of its frames (demoDummy.anim: hurt in every frame, hit in
-- the strike of the clip attack); turned to the left, toward the player who comes from the door, the direction of its
-- jab is flipped with its frames. Of the category prop: the sword hits it, the enemy does not.
local Dummy = {}

-- Seconds between two jabs
local EVERY = 1.5

Dummy.components = {
    -- The frames are mirrored about the anchor of the animation: at the right edge of the entity, the frames turned to
    -- the left cover its box
    animation = { set = "demoDummy", clip = "idle", offset = { 1, 0 } },
    hurtbox = { frame = "hurt", categories = { "prop" }, knockbackScale = 0, invincibleTime = 0.3 },
    hitbox = { frame = "hit", mask = { "actor" }, attack = "jab", direction = { 1, 0 }, knockback = 8, lift = 4,
               knockbackTime = 0.25 },
    flash = {},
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
    self.flash:play("#ffffff", 0.1)
end

-- The damage it took
function Dummy:damageTaken()
    return self.taken
end

return Dummy
