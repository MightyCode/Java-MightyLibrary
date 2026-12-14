-- The glue of the module tweaks: the values of a script the debug tools change (tweak set, the window, the page),
-- read by the script as the fields of a table the engine keeps up to date. One group of tweaks per script, made again
-- at each version of the script (its values changed by hand kept by Java). Receives the functions of Java (host),
-- writes the functions of the module (implement), returns the ones Java calls.
local host = ...

local h_group, h_value, h_watch, h_button = host.group, host.value, host.watch, host.button

-- The kinds of the values, as Java reads them
local FLOAT, INT, BOOL, STRING = 0, 1, 2, 3

-- By group (its integer from Java): the values the script reads, its monitors and its buttons by name
local values = {}
local monitors = {}
local buttons = {}
-- The main function of a file that declared its values: once per run of the file
local declared = setmetatable({}, { __mode = "k" })
-- The group of the main function of a file, for watch and button
local group_of = setmetatable({}, { __mode = "k" })

-- The fields a value may have besides its default (the first item)
local OPTIONS = { min = "number", max = "number", step = "number", description = "string", int = "boolean",
    choices = "table" }

-- The main function of the file that calls, and its info: level, the level of the script seen from here (3 when
-- the function of the module calls this one)
local function caller_main(fname, level)
    local info = getinfo(level, "Slf")
    if info == nil or info.what ~= "main" then
        error(format("tweaks.%s is called at the top of the file of a script, not in a function", fname), level)
    end
    return info
end

-- A value of the declaration: its kind, its default and its options read and checked
local function read_value(name, value)
    local default, options = value, nil
    if type(value) == "table" then
        options = value
        default = value[1]
        for key, field in pairs(value) do
            if key ~= 1 then
                local expected = OPTIONS[key]
                if expected == nil then
                    error(format("tweaks.declare: %s.%s: unknown field (fields: min, max, step, description, int, "
                        .. "choices)", name, tostring(key)), 3)
                end
                if type(field) ~= expected then
                    error(format("tweaks.declare: %s.%s: a %s expected, got %s", name, key, expected, type(field)), 3)
                end
            end
        end
    end
    local kind
    if type(default) == "number" then
        kind = (options ~= nil and options.int) and INT or FLOAT
        if kind == INT and tointeger(default) == nil then
            error(format("tweaks.declare: %s: an integer default expected for int, got %s", name, tostring(default)),
                3)
        end
    elseif type(default) == "boolean" then
        kind = BOOL
    elseif type(default) == "string" then
        kind = STRING
    else
        error(format("tweaks.declare: %s: a number, a boolean, a string or a table { default, ... } expected, "
            .. "got %s", name, type(default)), 3)
    end
    return kind, default, options
end

-- tweaks.declare { speed = 9, jump = { 3, int = true, min = 1, max = 5 }, mode = { "once", choices = {...} } }
implement("declare", function(declaration)
    local info = caller_main("declare", 3)
    if declared[info.func] then
        error("tweaks.declare: once per script (the values of the script are declared in one table)", 2)
    end
    if type(declaration) ~= "table" then
        error(format("tweaks.declare: a table of values expected, got %s", type(declaration)), 2)
    end
    local names = {}
    for name in pairs(declaration) do
        if type(name) ~= "string" then
            error(format("tweaks.declare: the values are named (a key %s)", tostring(name)), 2)
        end
        names[#names + 1] = name
    end
    sort(names)
    -- Checked before Java makes anything
    local read = {}
    for index, name in ipairs(names) do
        local kind, default, options = read_value(name, declaration[name])
        read[index] = { kind = kind, default = default, options = options or {} }
    end

    local group = h_group(info.short_src, info.currentline)
    declared[info.func] = true
    group_of[info.func] = group
    local raw = {}
    values[group] = raw
    monitors[group] = {}
    buttons[group] = {}
    for index, name in ipairs(names) do
        local value = read[index]
        local options = value.options
        local choices = nil
        if options.choices ~= nil then
            for position, choice in ipairs(options.choices) do
                if type(choice) ~= "string" then
                    error(format("tweaks.declare: %s.choices[%d]: a string expected, got %s", name, position,
                        type(choice)), 2)
                end
            end
            choices = concat(options.choices, "\n")
        end
        local number = (value.kind == FLOAT or value.kind == INT) and value.default or 0
        local flag = value.kind == BOOL and value.default or false
        local text = value.kind == STRING and value.default or ""
        local as_number, as_integer, as_flag, as_text = h_value(group, name, value.kind, number, flag, text,
            options.description or "", options.min, options.max, options.step, choices)
        if value.kind == FLOAT then
            raw[name] = as_number
        elseif value.kind == INT then
            raw[name] = as_integer
        elseif value.kind == BOOL then
            raw[name] = as_flag
        else
            raw[name] = as_text
        end
    end

    -- What the script reads: the values, never written by it
    local view = setmetatable({}, {
        __index = raw,
        __newindex = function(_, key)
            error(format("tweaks: '%s' is set by the debug tools (tweak set), not by the script", tostring(key)), 2)
        end,
        __metatable = false,
    })
    return protect(view)
end)

-- The group of the file that calls, declared before
local function group_of_caller(fname)
    local info = caller_main(fname, 4)
    local group = group_of[info.func]
    if group == nil then
        error(format("tweaks.%s: tweaks.declare comes first in the file", fname), 3)
    end
    return group
end

-- tweaks.watch("height", function() return height end): a value of the script the debug tools show
implement("watch", function(name, read)
    local group = group_of_caller("watch")
    if type(name) ~= "string" or type(read) ~= "function" then
        error("tweaks.watch: a name and a function expected", 2)
    end
    monitors[group][name] = read
    h_watch(group, name)
end)

-- tweaks.button("respawn", function() ... end): an action of the script the debug tools run (main thread)
implement("button", function(name, action)
    local group = group_of_caller("button")
    if type(name) ~= "string" or type(action) ~= "function" then
        error("tweaks.button: a name and a function expected", 2)
    end
    buttons[group][name] = action
    h_button(group, name)
end)

local glue = {}

-- A value changed by the debug tools: what the script reads from now on
function glue.set(group, name, value)
    local raw = values[group]
    if raw ~= nil then
        raw[name] = value
    end
end

-- What a monitor shows, as text
function glue.read(group, name)
    local read = monitors[group] and monitors[group][name]
    if read == nil then
        return ""
    end
    return tostring(read())
end

-- A button pressed
function glue.press(group, name)
    local action = buttons[group] and buttons[group][name]
    if action ~= nil then
        action()
    end
end

-- A group no longer used (a new version of its script, the script unloaded)
function glue.forget(group)
    values[group] = nil
    monitors[group] = nil
    buttons[group] = nil
end

-- The groups held (tests)
function glue.count()
    local count = 0
    for _ in pairs(values) do
        count = count + 1
    end
    return count
end

return glue
