-- The glue of the module commands: the commands a script declares, with the same help, completion and errors as the
-- commands of Java. The declaration is read here and given to Java node by node (the syntax tree of the command);
-- Java runs the command and calls back its function run with the arguments read. Receives the functions of Java
-- (host), writes the functions of the module (implement), returns the ones Java calls.
local host = ...

local h_command, h_literal, h_argument, h_executes, h_register = host.command, host.literal, host.argument,
    host.executes, host.register

-- The types of the arguments, as Java reads them
local TYPES = { int = true, number = true, bool = true, word = true, text = true, choice = true }
local LEVELS = { user = true, cheat = true, dev = true }
local FIELDS = { name = "string", level = "string", description = "string", args = "table", sub = "table",
    run = "function" }
-- A sub-command takes the name of its key and the level of its command
local SUB_FIELDS = { description = "string", args = "table", sub = "table", run = "function" }
local ARGUMENT_FIELDS = { optional = "boolean", description = "string", choices = "table" }

-- The functions run of the commands: command -> node -> function
local runs = {}
-- The arguments given to the next run, filled by Java
local pending = {}

-- The place of the declaration read (file:line), for its errors
local origin = ""

local function fail(message)
    error(origin .. "commands.declare: " .. message, 0)
end

-- A field of a declaration checked: its type, or nil
local function check_fields(what, declaration, fields)
    for key, value in pairs(declaration) do
        local expected = type(key) == "string" and fields[key] or nil
        if expected == nil and not (fields == ARGUMENT_FIELDS and (key == 1 or key == 2)) then
            fail(format("%s.%s: unknown field", what, tostring(key)))
        end
        if expected ~= nil and type(value) ~= expected then
            fail(format("%s.%s: a %s expected, got %s", what, key, expected, type(value)))
        end
    end
end

-- The arguments and the sub-commands of a level of the declaration, under the node of Java given
local function build(command, node, declaration, what, fields)
    check_fields(what, declaration, fields)
    local current = node
    local seen_optional = false
    for index, argument in ipairs(declaration.args or {}) do
        local where = format("%s.args[%d]", what, index)
        if type(argument) ~= "table" or type(argument[1]) ~= "string" or type(argument[2]) ~= "string" then
            fail(format("%s: { name, type, optional =, description = } expected", where))
        end
        check_fields(where, argument, ARGUMENT_FIELDS)
        if not TYPES[argument[2]] then
            fail(format("%s: unknown type '%s' (int, number, bool, word, text, choice)", where,
                argument[2]))
        end
        if seen_optional and not argument.optional then
            fail(format("%s: an argument that is not optional after an optional one", where))
        end
        seen_optional = seen_optional or argument.optional == true
        local choices = nil
        if argument[2] == "choice" then
            if argument.choices == nil or #argument.choices == 0 then
                fail(format("%s: a choice needs its choices", where))
            end
            choices = concat(argument.choices, "\n")
        end
        current = h_argument(command, current, argument[1], argument[2], argument.optional == true,
            argument.description or argument[1], choices)
    end
    if declaration.run ~= nil then
        h_executes(command, current, declaration.description or "")
        runs[command][current] = declaration.run
    end
    local names = {}
    for name in pairs(declaration.sub or {}) do
        if type(name) ~= "string" then
            fail(format("%s.sub: the sub-commands are named", what))
        end
        names[#names + 1] = name
    end
    sort(names)
    for _, name in ipairs(names) do
        local sub = declaration.sub[name]
        if type(sub) ~= "table" then
            fail(format("%s.sub.%s: a table expected, got %s", what, name, type(sub)))
        end
        local child = h_literal(command, node, name, sub.description or name)
        build(command, child, sub, what .. ".sub." .. name, SUB_FIELDS)
    end
    if declaration.run == nil and #names == 0 then
        fail(format("%s: a function run or sub-commands expected", what))
    end
end

-- commands.declare { name =, level =, description =, args = { { "count", "int", optional = true } }, sub = {...},
-- run = function(args, out) end }
implement("declare", function(declaration)
    local info = getinfo(2, "Sl")
    if info == nil or info.what ~= "main" then
        error("commands.declare is called at the top of the file of a script, not in a function", 2)
    end
    if type(declaration) ~= "table" then
        error(format("commands.declare: a table expected, got %s", type(declaration)), 2)
    end
    if type(declaration.name) ~= "string" then
        error("commands.declare: the command needs a name", 2)
    end
    local level = declaration.level or "dev"
    if not LEVELS[level] then
        error(format("commands.declare: %s: the level is user, cheat or dev, not %s", declaration.name,
            tostring(level)), 2)
    end
    if type(declaration.description) ~= "string" or declaration.description == "" then
        error(format("commands.declare: %s: the command needs a description", declaration.name), 2)
    end
    origin = format("%s:%d: ", info.short_src, info.currentline)
    local command, root = h_command(info.short_src, info.currentline, declaration.name, level,
        declaration.description)
    runs[command] = {}
    build(command, root, declaration, declaration.name, FIELDS)
    h_register(command)
end)

-- A JSON string of a text
local function quoted(text)
    return '"' .. text:gsub('[%c"\\]', function(c)
        if c == '"' then
            return '\\"'
        elseif c == "\\" then
            return "\\\\"
        end
        return format("\\u%04x", c:byte())
    end) .. '"'
end

-- The data of out as a JSON object: its names to numbers, strings and booleans (the other values left out)
local function encode(data)
    local parts = {}
    for key, value in pairs(data) do
        if type(key) == "string" then
            local kind = type(value)
            if kind == "number" and value == value and value ~= 1 / 0 and value ~= -1 / 0 then
                parts[#parts + 1] = quoted(key) .. ":" .. tostring(value)
            elseif kind == "string" then
                parts[#parts + 1] = quoted(key) .. ":" .. quoted(value)
            elseif kind == "boolean" then
                parts[#parts + 1] = quoted(key) .. ":" .. tostring(value)
            end
        end
    end
    return "{" .. concat(parts, ",") .. "}"
end

local glue = {}

-- An argument of the next run
function glue.arg(name, value)
    pending[name] = value
end

-- Runs the function of the node of a command with the arguments given: the message and the data (JSON) of the result
function glue.run(command, node)
    local args = pending
    pending = {}
    local run = runs[command] and runs[command][node]
    if run == nil then
        error(format("no function run for the node %d of the command %d", node, command), 0)
    end
    local out = { data = {} }
    local returned = run(args, out)
    local message = out.message
    if message == nil and type(returned) == "string" then
        message = returned
    end
    if message ~= nil and type(message) ~= "string" then
        message = tostring(message)
    end
    return message or "", type(out.data) == "table" and encode(out.data) or "{}"
end

-- A command no longer used (a new version of its script, the script unloaded)
function glue.forget(command)
    runs[command] = nil
end

return glue
