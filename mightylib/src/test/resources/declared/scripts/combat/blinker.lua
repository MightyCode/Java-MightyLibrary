-- A fighter that blinks by its animation (given by the test, without renderer) while invincible
local Blinker = {}

function Blinker:hide()
    self.animation:setVisible(false)
end

function Blinker:show()
    self.animation:setVisible(true)
end

function Blinker:visible()
    return self.animation:isVisible()
end

-- Whether it has a clip, and its frames
function Blinker:clipFrames(clip)
    return self.animation:has(clip), self.animation:frames(clip)
end

return Blinker
