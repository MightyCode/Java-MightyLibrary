-- A door that stops the light of the torch (an occluder of its size), opened by the lever (signal power); its state
-- is kept (self.saved)
local Door = {}

Door.components = {
    occluder = { enabled = true },
}

function Door:init()
    self.occluder:setEnabled(not (self.saved.open or false))
end

function Door:onSignal(name, value)
    if name == "power" then
        self.occluder:setEnabled(not value)
        self.saved.open = value
    end
end

return Door
