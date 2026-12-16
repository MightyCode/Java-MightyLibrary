-- Fails in its update (ScriptComponentTest)
local Crash = {}
function Crash.update(self, dt)
    error("boom")
end
return Crash
