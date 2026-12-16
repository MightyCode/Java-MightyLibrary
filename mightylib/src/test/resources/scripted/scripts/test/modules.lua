-- The modules of the engine called from the script of an entity (ScriptModulesTest)
local Modules = {}

function Modules.say(self, text)
    log.info(text)
end

function Modules.find(self, name)
    local found = entities.find(name)
    return found ~= nil and found:name() or nil
end

function Modules.count(self, script)
    return #entities.byScript(script)
end

function Modules.around(self, x, y, width, height)
    return #entities.findIn(x, y, width, height)
end

-- A flat table given to a function of Java (TABLE): every kind of value, an entity found by its name
function Modules.give(self, name)
    probe.keep({ count = 3, scale = 1.5, label = "hi", on = true, owner = entities.find(name) })
end

function Modules.giveNothing(self)
    probe.maybe()
end

function Modules.giveNested(self)
    probe.keep({ inner = { 1 } })
end

function Modules.giveFunction(self)
    probe.keep({ act = function() end })
end

function Modules.giveList(self)
    probe.keep({ 1, 2 })
end

function Modules.giveNumber(self)
    probe.keep(3)
end

return Modules
