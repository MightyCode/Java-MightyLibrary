-- The glue of the module random: the named streams of the random draws of the engine, with the rules of math.random
-- (random_bounds of the prelude). Receives the functions of Java (host), writes the functions of the module (implement).
local host = ...

local h_find, h_number, h_integer = host.find, host.number, host.integer

local EFFECTS = "mightylib:effects"

-- By name of a stream met once, its place in the list of Java
local places = {}

implement("effects", function(...)
    local low, high = random_bounds("random.effects", 1, select("#", ...), ...)
    local place = places[EFFECTS]
    if place == nil then
        place = h_find(EFFECTS)
        places[EFFECTS] = place
    end
    if low == nil then
        return h_number(place)
    end
    return h_integer(place, low, high)
end)

implement("stream", function(name, ...)
    if type(name) ~= "string" then
        error(format("random.stream: argument 1 (name): string expected, got %s", type(name)), 2)
    end
    local low, high = random_bounds("random.stream", 2, select("#", ...), ...)
    local place = places[name]
    if place == nil then
        place = h_find(name)
        places[name] = place
    end
    if low == nil then
        return h_number(place)
    end
    return h_integer(place, low, high)
end)
