-- Makes an entity of a script during its update (ScriptReservedTest): its table at once, a field written before its
-- init, a method refused before it enters
local Maker = {}

function Maker:update(dt)
    if self.made ~= nil then
        return
    end
    local made = maker.make("made/made")
    self.made = made
    made.owner = self
    local ok, message = pcall(made.x, made)
    self.refused = not ok and message or "accepted"
    local sent, sendMessage = pcall(made.emit, made, "hello")
    self.sendRefused = not sent and sendMessage or "accepted"
end

function Maker:refusal()
    return self.refused
end

function Maker:sendRefusal()
    return self.sendRefused
end

function Maker:madeX()
    return self.made:x()
end

return Maker
