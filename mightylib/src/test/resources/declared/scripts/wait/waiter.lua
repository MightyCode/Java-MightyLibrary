-- Waits by the name of a method (ScriptWaitsTest): rings once its time is up, before its update of that tick
local Waiter = {}

function Waiter:init()
    self.rings = 0
    self.log = ""
end

function Waiter:update(dt)
    self.log = self.log .. "u"
end

function Waiter:ring()
    self.rings = self.rings + 1
    self.log = self.log .. "r"
end

function Waiter:again()
    self.rings = self.rings + 1
    self:after(0, "again")
end

function Waiter:wait(seconds, method)
    self:after(seconds, method or "ring")
end

function Waiter:waitSaved(seconds)
    self:after(seconds, "ring", true)
end

function Waiter:repeatSaved(seconds)
    self:every(seconds, "again", true)
end

function Waiter:left(method)
    return self:waitLeft(method) or -1
end

function Waiter:stop()
    return self:cancel("ring")
end

function Waiter:waitUnknown()
    self:after(1, "nothing")
end

function Waiter:waitNegative()
    self:after(-1, "ring")
end

function Waiter:onRemoved()
    if self.armOnRemoved then
        self:after(0, "ring")
    end
end

function Waiter:armWhenRemoved()
    self.armOnRemoved = true
end

function Waiter:cancelRing()
    self:cancel("ring")
end

function Waiter:mark()
    self.marked = true
end

function Waiter:isMarked()
    return self.marked == true
end

function Waiter:count()
    return self.rings
end

function Waiter:history()
    return self.log
end

function Waiter:repeatEvery(seconds)
    self:every(seconds, "ring")
end

return Waiter
