-- The glue of the module options: the values of the options of the player, read by the type of each one. Receives the
-- functions of Java (host), writes the function of the module (implement).
local host = ...

local h_find = host.find
-- By kind of ScriptOptions, the function that reads the value
local readers = { host.flag, host.integer, host.number, host.text }

-- By identifier of an option met once, its place in the list of Java and its reader
local places, reads = {}, {}

implement("get", function(name)
    local read = reads[name]
    if read ~= nil then
        return read(places[name])
    end
    if type(name) ~= "string" then
        error(format("options.get: argument 1 (option): string expected, got %s", type(name)), 2)
    end
    local place, kind = h_find(name)
    read = readers[kind]
    places[name] = place
    reads[name] = read
    return read(place)
end)
