-- A door (ScriptComponentTest): opened or closed by the signal "power", kept in self.saved
local Door = {}

function Door.init(self)
    self.open = self.saved.open or false
    self.signals = 0
end

function Door.onSignal(self, name, value, sender)
    if name == "power" then
        self.open = value
        self.saved.open = value
        self.signals = self.signals + 1
        self.openedBy = sender
    end
end

function Door.isOpen(self)
    return self.open
end

function Door.signalCount(self)
    return self.signals
end

function Door.openedByName(self)
    local by = self.openedBy
    if by == nil then
        return nil
    end
    local name = by:name()
    return name
end

return Door
