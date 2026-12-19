-- The values that cross between Java and a script (ScriptComponentTest)
local Values = {}

function Values.onSignal(self, name, value, sender)
    self.lastName = name
    self.last = value
    self.typeOfLast = math.type(value) or type(value)
    self.lastSender = sender
end

function Values.lastType(self)
    return self.typeOfLast
end

function Values.lastText(self)
    return tostring(self.last)
end

function Values.lastIsSender(self)
    return rawequal(self.last, self.lastSender)
end

function Values.prop(self, name)
    local value = self.props[name]
    return value
end

function Values.propType(self, name)
    local value = self.props[name]
    return math.type(value) or type(value)
end

function Values.linkName(self, name)
    local linked = self.props[name]
    if linked == nil then
        return nil
    end
    local text = linked:name()
    return text
end

function Values.writeProp(self)
    self.props.Power = 4
end

-- Publishes each kind of value on the topic "bus"
function Values.publishAll(self)
    self:publish("bus", 3)
    self:publish("bus", 1.5)
    self:publish("bus", true)
    self:publish("bus", "text")
    self:publish("bus", self)
    self:publish("bus", nil)
    self:publish("bus", 1 << 40)
end

function Values.publishTable(self)
    self:publish("bus", {})
end

function Values.save(self, key, value)
    self.saved[key] = value
end

function Values.saveTable(self)
    self.saved.bad = {}
end

function Values.read(self, key)
    local value = self.saved[key]
    return value
end

function Values.senderType(self)
    return type(self.lastSender)
end

-- Gives the last value received (an entity that may have left) to Java
function Values.publishLast(self)
    self:publish("bus", self.last)
end

-- The keys the engine keeps cannot be replaced, rawset included
function Values.replaceProps(self)
    self.props = {}
end

function Values.replaceSaved(self)
    self.saved = 1
end

function Values.rawsetMethod(self)
    rawset(self, "send", function() end)
end

function Values.rawsetProps(self)
    rawset(self, "props", {})
end

-- The list of links Doors: its count and the names of its entities, by ipairs
function Values.doorNames(self)
    local doors = self.props.Doors
    local names = {}
    for index, door in ipairs(doors) do
        names[index] = door:name()
    end
    return #doors .. ":" .. table.concat(names, ",")
end

function Values.sameDoors(self)
    return rawequal(self.props.Doors, self.props.Doors)
end

function Values.openDoors(self, value)
    return self:send("Doors", "power", value)
end

-- The list of values Values (each kind once) and the empty list
function Values.listValues(self)
    local values = self.props.Values
    local counted = 0
    for _ in ipairs(values) do
        counted = counted + 1
    end
    return #values .. "|" .. counted .. "|" .. values[1] .. "|" .. values[2] .. "|" .. tostring(values[3]) .. "|"
            .. values[4] .. "|" .. values[5].Blur .. "|" .. values[6][1] .. "|" .. #self.props.Empty
end

function Values.writeList(self)
    self.props.Values[1] = 4
end

function Values.writeLinks(self)
    self.props.Doors[1] = 4
end

return Values
