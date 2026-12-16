-- The enemy of LuaPlatformer2D: it waits behind the door of its property Door and patrols between props.Left and
-- props.Right (units) while that door is open. It reads the state of the door in init (a room entered again announces
-- nothing) and follows the topic on which the door says that its transition is over. Its contact hurts the player;
-- it is knocked back by the sword and blinks while it is invincible.
local Enemy = {}

-- Units per second
local SPEED = 2
-- Seconds the enemy is shown, then hidden, while it blinks
local BLINK = 0.08

Enemy.components = {
    body = { categories = { "enemy" }, collidesWith = { "solid" } },
    hurtbox = { categories = { "enemy" }, invincibleTime = 0.6 },
    hitbox = { repeats = true, attack = "contact", mask = { "actor" }, knockback = 10, lift = 6, knockbackTime = 0.3 },
    -- The feet of the slime at the bottom of the box
    animation = { set = "slime", offset = { 0.75, 1.75 } },
}

-- The door is before the enemy in the map: its init has run, its state can be read
function Enemy:init()
    self.direction = 1
    self.blinking = 0
    self.patrolling = false
    local door = self.props.Door
    if door ~= nil then
        self.patrolling = door:isOpen()
        self.topic = door.props.Topic
        if self.topic ~= "" then
            self:subscribe(self.topic)
        end
    end
end

function Enemy:onSignal(name, value, sender)
    if name == self.topic then
        self.patrolling = value
    end
end

function Enemy:update(dt)
    self:blink(dt)
    -- Pushed back by a hit: the engine moves the body until the end of the push
    if self.hurtbox:knockbackRemaining() > 0 then
        return
    end
    local _, vy = self.body:velocity()
    if not self.patrolling then
        self.body:setVelocity(0, vy)
        return
    end
    local x = self:x()
    if x <= self.props.Left then
        self.direction = 1
    elseif x >= self.props.Right then
        self.direction = -1
    end
    self.body:setVelocity(self.direction * SPEED, vy)
end

-- Hidden one moment out of two while invincible, shown otherwise
function Enemy:blink(dt)
    if self.hurtbox:isInvincible() then
        self.blinking = self.blinking + dt
        self.animation:setVisible(math.floor(self.blinking / BLINK) % 2 == 0)
    elseif self.blinking > 0 then
        self.blinking = 0
        self.animation:setVisible(true)
    end
end

function Enemy:isPatrolling()
    return self.patrolling
end

return Enemy
