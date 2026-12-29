-- The glue of the module save: the values of the save played, by the type of each one. Receives the functions of Java
-- (host), writes the functions of the module (implement).
local host = ...

local h_find, h_get, h_set, h_exists = host.find, host.get, host.set, host.exists

-- The kinds of ScriptValues, with an integer, a number and a text
local NIL, FALSE, TRUE, INTEGER, FLOAT, TEXT = 0, 1, 2, 3, 4, 5

-- By identifier met once, its place in the list of Java
local places = {}

implement("get", function(name)
    local place = places[name]
    if place == nil then
        if type(name) ~= "string" then
            error(format("save.get: argument 1 (name): string expected, got %s", type(name)), 2)
        end
        -- Called from here: the line of its error is the one of the script
        place = h_find(name, false)
        places[name] = place
    end
    local kind, integer, number, text = h_get(place)
    if kind == INTEGER then
        return integer
    elseif kind == FLOAT then
        return number
    elseif kind == TEXT then
        return text
    elseif kind == NIL then
        return nil
    end
    return kind == TRUE
end)

implement("set", function(name, value)
    local place = places[name]
    if place == nil then
        if type(name) ~= "string" then
            error(format("save.set: argument 1 (name): string expected, got %s", type(name)), 2)
        end
        place = h_find(name, true)
        places[name] = place
    end
    local kind = type(value)
    if kind == "nil" then
        h_set(place, NIL, 0, 0.0)
    elseif kind == "boolean" then
        h_set(place, value and TRUE or FALSE, 0, 0.0)
    elseif kind == "string" then
        h_set(place, TEXT, 0, 0.0, value)
    elseif kind ~= "number" then
        error(format("save.set: %s: a %s cannot be saved (nil, boolean, number or string)", name, kind), 2)
    elseif math_type(value) == "integer" then
        h_set(place, INTEGER, value, 0.0)
    else
        h_set(place, FLOAT, 0, value)
    end
end)

implement("exists", function()
    return h_exists()
end)
