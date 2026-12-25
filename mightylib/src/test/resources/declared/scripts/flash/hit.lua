local Hit = {}
Hit.components = { flash = {} }

function Hit:play(color, seconds)
    self.flash:play(color, seconds)
end

function Hit:blink(color, period, seconds)
    self.flash:blink(color, period, seconds)
end

function Hit:stop()
    self.flash:stop()
end

function Hit:flashing()
    return self.flash:isActive()
end

return Hit
