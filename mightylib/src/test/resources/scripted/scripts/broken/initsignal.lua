-- Sends a signal from init (ScriptComponentTest)
local Early = {}
function Early.init(self)
    self:emit("hello", 1)
end
return Early
