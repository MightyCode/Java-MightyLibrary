-- The player of LuaPlatformer2D, written only in Lua: its body, its sword (a hitbox it activates), its hurtbox and its
-- animation are declared; it reads the actions of the demo (module input). It interacts with what it reaches by
-- calling onInteract of that entity, a callback of the demo: Lua calls Lua. It declares the command demo:brokenlever.
local Player = {}
local T = tweaks.declare {
    speed = { 6, min = 0, max = 20, step = 0.5, description = "Running speed, units per second" },
    jump = { 13, min = 0, max = 30, step = 0.5, description = "Speed of a jump, units per second" },
    reach = { 0.5, min = 0, max = 3, step = 0.25, description = "How far the player reaches what it uses, units" },
}

local LEFT, RIGHT = "demo:move_left_2d", "demo:move_right_2d"
local JUMP, INTERACT, STRIKE = "demo:jump", "demo:interact", "demo:strike"
-- Seconds the sword hits
local STRIKE_TIME = 0.25

Player.components = {
    body = {},
    -- Hit by the contact of the enemy (category actor, the default)
    hurtbox = { invincibleTime = 1 },
    -- A sweep on both sides, active while the player strikes
    hitbox = { box = { -0.6, 0.1, 1.95, 0.7 }, mask = { "enemy", "prop" }, attack = "sword", knockback = 8, lift = 4,
               knockbackTime = 0.2, active = false },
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

function Player:strike()
    self.striking = true
    self.animation:play("attack", true)
    self.hitbox:activate()
    self:after(STRIKE_TIME, "sheathe")
end

function Player:sheathe()
    self.hitbox:deactivate()
    self.striking = false
end

return Player
