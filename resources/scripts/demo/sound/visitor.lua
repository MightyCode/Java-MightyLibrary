-- The visitor of the room of sounds of Sound2D. The scene asks it to listen (listen, a function it calls): the placed
-- sounds are then heard from its middle and the move keys move it; asked to stop, it stands still. Its properties
-- Left, Right, Up and Down say how far it goes from its start, units.
local Visitor = {}

local LEFT, RIGHT = "demo:move_left_2d", "demo:move_right_2d"
local UP, DOWN = "demo:move_up_2d", "demo:move_down_2d"
-- Units per second
local SPEED = 260

function Visitor:init()
    self.startX, self.startY = self:x(), self:y()
    self.listening = false
end

function Visitor:listen(listening)
    self.listening = listening
    if listening then
        sound.listen(self)
    end
end

-- -1, 0 or 1
local function axis(negative, positive)
    local value = 0
    if input.held(negative) then
        value = value - 1
    end
    if input.held(positive) then
        value = value + 1
    end
    return value
end

function Visitor:update(dt)
    if not self.listening then
        return
    end
    local step = SPEED * dt
    local x = self:x() + axis(LEFT, RIGHT) * step
    local y = self:y() + axis(UP, DOWN) * step
    self:setPosition(
        math.max(self.startX - self.props.Left, math.min(self.startX + self.props.Right, x)),
        math.max(self.startY - self.props.Up, math.min(self.startY + self.props.Down, y)))
end

return Visitor
