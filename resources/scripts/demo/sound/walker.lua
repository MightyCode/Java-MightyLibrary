-- The walker of the room of sounds of Sound2D: it goes back and forth over its property Distance (units) and carries
-- a sound. A key of the scene kills it (die): its loop fades with it, the short sound it plays when it goes is heard
-- to its end, from where it died. In a room that is left, that short sound is not played.
local Walker = {}

-- Units per second
local SPEED = 70

Walker.components = {
    sound = { name = "chime", loop = true, volume = 0.6, pitch = 1.25, range = 130, fullVolumeRadius = 15 },
}

function Walker:init()
    self.startX = self:x()
    self.direction = 1
end

function Walker:update(dt)
    local walked = self:x() - self.startX
    if walked <= 0 then
        self.direction = 1
    elseif walked >= self.props.Distance then
        self.direction = -1
    end
    self:moveBy(self.direction * SPEED * dt, 0)
end

function Walker:die()
    self:destroy()
end

function Walker:onRemoved()
    self:playSound("selectmp3", 0.6, 0.7)
end

return Walker
