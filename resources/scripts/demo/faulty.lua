-- Two mistakes for the scene LuaScripts2D: the engine reports each of them and goes on.
local Faulty = {}

-- Reads a field of nothing: an error with this file and its line
function Faulty.fail()
    local missing = nil
    return missing.field
end

-- Never ends: stopped by the budget of instructions of a call (tweak scripting.budget)
function Faulty.forever()
    local count = 0
    while true do
        count = count + 1
    end
end

return Faulty
