-- The player of LuaPlatformer2D, written only in Lua: its body, its sword (a hitbox it activates), its hurtbox and its
-- animation are declared; it reads the actions of the demo (module input). The sword strikes on the side the player
-- faces, upward with up held, downward with down held in the air (its box moved by setBox); a strike that lands
-- freezes the time of the game for a moment (hit stop), one downward makes the player bounce. Invincible after a hit,
-- the player blinks. It interacts with what it reaches by calling onInteract of that entity, a callback of the demo:
-- Lua calls Lua. It declares the command demo:brokenlever.
local Player = {}
local T = tweaks.declare {
    speed = { 6, min = 0, max = 20, step = 0.5, description = "Running speed, units per second" },
    jump = { 13, min = 0, max = 30, step = 0.5, description = "Speed of a jump, units per second" },
    reach = { 0.5, min = 0, max = 3, step = 0.25, description = "How far the player reaches what it uses, units" },
    hit_stop = { 0.1, min = 0, max = 0.5, step = 0.02,
                 description = "Seconds the time of the game freezes when the sword lands, 0 for none" },
    bounce = { 10, min = 0, max = 30, step = 0.5,
               description = "Upward speed given by a downward strike that lands, units per second" },
}

local LEFT, RIGHT = "demo:move_left_2d", "demo:move_right_2d"
local UP, DOWN = "demo:move_up_2d", "demo:move_down_2d"
local JUMP, INTERACT, STRIKE = "demo:jump", "demo:interact", "demo:strike"
-- Seconds the sword hits
local STRIKE_TIME = 0.25
-- Seconds the player is shown, then hidden, while it blinks
local BLINK = 0.08

-- The boxes of the sword, units from the top left corner of the player (12 x 14 pixels: 0.75 x 0.875 units, y down)
local RIGHT_BOX = { 0.25, 0.1, 1.1, 0.7 }
local LEFT_BOX = { -0.6, 0.1, 1.1, 0.7 }
local UP_BOX = { -0.3, -1.1, 1.35, 1.2 }
local DOWN_BOX = { -0.2, 0.5, 1.15, 1.1 }

Player.components = {
    body = {},
    -- Hit by the contact of the enemy (category actor, the default)
    hurtbox = { invincibleTime = 1 },
    -- The sword, active while the player strikes; its box and its direction are set at each strike
    hitbox = { box = RIGHT_BOX, mask = { "enemy", "prop" }, attack = "sword", direction = { 1, 0 }, knockback = 8,
               lift = 4, knockbackTime = 0.2, active = false },
    -- The feet of the knight at the bottom of the box
    animation = { set = "knight", clip = "idle", offset = { 0.375, 0.875 } },
}

-- The table of the results of entities.findIn, kept: nothing allocated per interaction
local near = {}

-- The command demo:brokenlever asks for broken levers, the player makes them at its next update (a command runs
-- outside of any entity: an entity creates them)
local asked = 0
commands.declare {
    name = "brokenlever",
    level = "cheat",
    description = "Makes a broken lever next to the player of LuaPlatformer2D: pulled, its script fails",
    run = function(args, out)
        asked = asked + 1
        out.message = "A broken lever next to the player"
    end,
}

function Player:init()
    self.striking = false
    -- 1 facing right, -1 left
    self.facing = 1
    -- The direction of the strike in progress, y down
    self.strikeY = 0
    self.blinking = 0
end

function Player:update(dt)
    local direction = 0
    if input.held(LEFT) then
        direction = direction - 1
    end
    if input.held(RIGHT) then
        direction = direction + 1
    end
    -- Pushed back by a hit: the engine moves the body until the end of the push
    if self.hurtbox:knockbackRemaining() <= 0 then
        local _, vy = self.body:velocity()
        if input.pressed(JUMP) and self.body:isOnGround() then
            vy = -T.jump
        end
        self.body:setVelocity(direction * T.speed, vy)
    end
    if direction ~= 0 then
        self.facing = direction
        self.animation:setFlipX(direction < 0)
    end
    if input.pressed(INTERACT) then
        self:interact()
    end
    if input.pressed(STRIKE) and not self.striking then
        self:strike()
    end
    if not self.striking then
        self.animation:play(direction ~= 0 and "walk" or "idle")
    end
    self:blink(dt)
    while asked > 0 do
        asked = asked - 1
        self:spawn("demo/platformer/brokenLever", 1, -0.125, { width = 1, height = 1 })
    end
end

-- The first entity in reach that answers onInteract
function Player:interact()
    local found = entities.findIn(self:x() - T.reach, self:y(), self:width() + 2 * T.reach, self:height(), near)
    for index = 1, #found do
        local other = found[index]
        if other ~= self and other.onInteract ~= nil and other:onInteract(self) then
            return true
        end
    end
    return false
end

-- The direction is read now: up held strikes upward, down held in the air downward, else on the side faced
function Player:strike()
    local box
    if input.held(UP) then
        box = UP_BOX
        self.strikeY = -1
        self.hitbox:setDirection(0, -1)
    elseif input.held(DOWN) and not self.body:isOnGround() then
        box = DOWN_BOX
        self.strikeY = 1
        self.hitbox:setDirection(0, 1)
    else
        box = self.facing < 0 and LEFT_BOX or RIGHT_BOX
        self.strikeY = 0
        self.hitbox:setDirection(self.facing, 0)
    end
    self.hitbox:setBox(box[1], box[2], box[3], box[4])
    self.striking = true
    self.animation:play("attack", true)
    self.hitbox:activate()
    self:after(STRIKE_TIME, "sheathe")
end

-- The sword landed: the hit stop, and a bounce off what a downward strike hit
function Player:onHitLanded(target, damage, attack, dx, dy)
    if T.hit_stop > 0 then
        time.freeze(T.hit_stop)
    end
    if self.strikeY > 0 then
        local vx = self.body:velocity()
        self.body:setVelocity(vx, -T.bounce)
    end
end

-- Hidden one moment out of two while invincible, shown otherwise
function Player:blink(dt)
    if self.hurtbox:isInvincible() then
        self.blinking = self.blinking + dt
        self.animation:setVisible(math.floor(self.blinking / BLINK) % 2 == 0)
    elseif self.blinking > 0 then
        self.blinking = 0
        self.animation:setVisible(true)
    end
end

-- The direction of the last strike, y down
function Player:strikeDirection()
    local x, y = 0, 0
    if self.strikeY ~= 0 then
        y = self.strikeY
    else
        x = self.facing
    end
    return x, y
end

function Player:sheathe()
    self.hitbox:deactivate()
    self.striking = false
end

return Player
