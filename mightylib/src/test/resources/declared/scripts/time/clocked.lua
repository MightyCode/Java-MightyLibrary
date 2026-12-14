-- An entity that follows the clock of its world (EntityWorldClockTest): its updates, the sum of their dt, its signals
local Clocked = {}

function Clocked:init()
    self.updates = 0
    self.total = 0
    self.signals = 0
    self.rings = 0
end

function Clocked:update(dt)
    self.updates = self.updates + 1
    self.total = self.total + dt
end

function Clocked:onSignal(name, value, sender)
    self.signals = self.signals + 1
end

function Clocked:ring()
    self.rings = self.rings + 1
end

function Clocked:wait(seconds)
    self:after(seconds, "ring")
end

function Clocked:updateCount()
    return self.updates
end

function Clocked:dtTotal()
    return self.total
end

function Clocked:signalCount()
    return self.signals
end

function Clocked:ringCount()
    return self.rings
end

return Clocked
