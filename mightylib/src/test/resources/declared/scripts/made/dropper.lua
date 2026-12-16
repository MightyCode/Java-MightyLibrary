-- Makes an entity then removes it before it enters (ScriptReservedTest): its table dies
local Dropper = {}

function Dropper:update(dt)
    if self.done then
        return
    end
    self.done = true
    local made = maker.make("made/made")
    made.owner = self
    maker.drop(made)
    self.aliveAfter = made:isAlive()
end

function Dropper:wasAliveAfter()
    return self.aliveAfter
end

return Dropper
