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

return Modules
