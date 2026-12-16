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

return Blinker
