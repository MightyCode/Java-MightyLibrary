-- scripts/door.lua: a door, opened and closed by the signal "power"
local Door = {}

function Door.init(self)
    self.open = self.saved.open or false
end

function Door.onSignal(self, name, value, sender)
    if name == "power" then
        self.open = value
        self.saved.open = value
    end
end

-- Read by the game
function Door.isOpen(self)
    return self.open
end

return Door
