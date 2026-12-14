-- Asks Java which entity calls (ScriptEntityValuesTest): the one of the callback or of the call of the game, the
-- innermost when a call of the game runs inside another one
local Caller = {}

function Caller.update(self, dt)
    self.inUpdate = world.callerName()
end

function Caller.run(self, other)
    local before = world.callerName()
    world.poke(other)
    return before, other.seen, world.callerName()
end

function Caller.poked(self)
    self.seen = world.callerName()
end

function Caller.seenInUpdate(self)
    return self.inUpdate
end

return Caller
