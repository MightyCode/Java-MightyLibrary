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

-- The module physics and the body of an entity: names of the entities found, joined by commas
function Modules.bodies(self, x, y, width, height, category, category2)
    local names = {}
    for index, entity in ipairs(physics.bodiesIn(x, y, width, height, category, category2)) do
        names[index] = entity:name()
    end
    return table.concat(names, ",")
end

function Modules.fitsAt(self, x, y, width, height)
    return physics.fits(x, y, width, height)
end

function Modules.bodyFits(self)
    return self.body:fits()
end

function Modules.inWorld(self, name)
    return entities.find(name).body:isInWorld()
end

function Modules.crosses(self, x0, y0, x1, y1, category, category2)
    -- Not a tail call, which keeps no line
    local crosses = physics.crossesSolid(x0, y0, x1, y1, category, category2)
    return crosses
end

function Modules.ray(self, x0, y0, x1, y1, category, category2)
    local x, y, side, entity = physics.rayCast(x0, y0, x1, y1, category, category2)
    return table.concat({tostring(x), tostring(y), tostring(side), entity and entity:name() or "nil"}, " ")
end

function Modules.bodiesAt(self, x, y, category, category2)
    local names = {}
    for index, entity in ipairs(physics.bodiesAt(x, y, category, category2)) do
        names[index] = entity:name()
    end
    return table.concat(names, ",")
end

return Modules
