-- The wheel of the mill turns, and is heard, while the sluice is open
local Mill = {}

Mill.components = {
    sound = { name = "millWheel", loop = true, autoPlay = false, range = 12, fadeOut = 0.5 },
}

function Mill:onSignal(name, value)
    if name == "power" then
        if value then
            self.sound:play()
        else
            self.sound:stop()
        end
    end
end

function Mill:isTurning()
    return self.sound:isPlaying()
end

return Mill
