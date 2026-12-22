-- The machine of the room of sounds of Sound2D: a sound that lasts, declared, silent until its lever is on (signal
-- power) and stopped in a fade when it is off.
local Machine = {}

Machine.components = {
    sound = { name = "chime", loop = true, autoPlay = false, volume = 0.6, pitch = 0.75, range = 130,
              fullVolumeRadius = 25, fadeOut = 0.6 },
}

function Machine:onSignal(name, value)
    if name == "power" then
        if value then
            self.sound:play()
        else
            self.sound:stop()
        end
    end
end

function Machine:isRunning()
    return self.sound:isPlaying()
end

return Machine
