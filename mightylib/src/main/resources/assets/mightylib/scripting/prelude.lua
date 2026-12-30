-- The sandbox of the scripts. The script service runs this file once in a new Lua state, in the real global table,
-- before any script: it receives the functions of the engine (host) and returns the ones the engine calls (kernel).
-- A script never sees a global of this file: it runs in `env`, which only reads `globals`.
local host = ...

local assert, error, getmetatable, ipairs, next, pairs, pcall, rawequal, rawget, rawlen, rawset, select, setmetatable,
    tonumber, tostring, type, xpcall = assert, error, getmetatable, ipairs, next, pairs, pcall, rawequal, rawget,
    rawlen, rawset, select, setmetatable, tonumber, tostring, type, xpcall
-- Kept by the engine, never given to a script: compiling code, the garbage collector, the stack of an error, the
-- count of the instructions
local compile, collect, traceback, sethook, getinfo = load, collectgarbage, debug.traceback, debug.sethook,
    debug.getinfo
local math, string, table, utf8 = math, string, table, utf8
local format, concat = string.format, table.concat
local host_print, host_intern, host_tick, host_exhausted = host.print, host.intern, host.tick, host.exhausted
local host_random_number, host_random_integer = host.random_number, host.random_integer

-- Nothing stays in the real globals (java, load, dofile, debug...): what a script may use is in `globals`
local real_globals = _G
for name in pairs(real_globals) do
    real_globals[name] = nil
end

-- Compiled code is never accepted, so never produced
string.dump = nil
-- ("x"):rep(3) reads the string library through this metatable: a script cannot read or replace it
getmetatable("").__metatable = false

-- Lua cuts the start of the path of a file above this many bytes in its messages (LUA_IDSIZE of the native library):
-- such a file is compiled under a short tag, and the tag is replaced by the whole path wherever a message leaves Lua
-- (the handler of the engine, pcall and xpcall, the compiler, getinfo of the glues, where of Java)
local LONGEST_PATH = 59
local TAG = "<script:%d>"
-- By path its tag, by tag its path: one entry per path compiled, kept until the state closes
local tags, paths = {}, {}
local tag_count = 0

-- The name given to the compiler for a file ("@" and its path)
local function chunk_name(name)
    if #name - 1 <= LONGEST_PATH then
        return name
    end
    local path = name:sub(2)
    local tag = tags[path]
    if tag == nil then
        tag_count = tag_count + 1
        tag = format(TAG, tag_count)
        tags[path] = tag
        paths[tag] = path
    end
    return "=" .. tag
end

-- A message with the whole path of each file it names; any other value as it is
local function whole(message)
    if tag_count == 0 or type(message) ~= "string" then
        return message
    end
    return (string.gsub(message, "<script:%d+>", paths))
end

-- `return self:x()` is a tail call: the frame of the script is gone when x runs, so the level an error asks for names
-- the caller of the script, or nothing when the engine called it. raiser: for the function which calls this one, the
-- level of the function which raises; level: the one it gives to error. Returns the level to give (0: no line is
-- left) and whether a tail call lost the line meant: the frame meant has none and a function under it was called so
local function meant(raiser, level)
    local wanted = getinfo(raiser + level, "l")
    if wanted ~= nil and wanted.currentline > 0 then
        return level, false
    end
    local tail = false
    for at = raiser + 1, raiser + level - 1 do
        local info = getinfo(at, "t")
        if info ~= nil and info.istailcall then
            tail = true
            break
        end
    end
    if not tail then
        return level, false
    end
    local at = raiser + level + 1
    while true do
        local info = getinfo(at, "l")
        if info == nil then
            return 0, true
        end
        if info.currentline > 0 then
            return at - raiser, true
        end
        at = at + 1
    end
end

-- What ends the message of an error whose line was lost in a tail call (found: a line of a caller was taken)
local function tail_note(found)
    return format(" (raised under a 'return f(...)' that ends a function: this tail call keeps no line%s; "
        .. "'local r = f(...) return r' keeps it)", found and ", the one given is the nearest caller's" or "")
end

-- error for this file and the glues, whose messages are meant for a line of a script; the scripts keep the one of Lua
local lua_error = error
function error(message, level)
    level = level or 1
    if level < 2 or type(message) ~= "string" then
        lua_error(message, level > 0 and level + 1 or 0)
    end
    local at, lost = meant(2, level)
    if lost then
        message = message .. tail_note(at > 0)
    end
    lua_error(message, at > 0 and at + 1 or 0)
end

-- The tables no script may write, rawset included: the environment and the modules
local protected = setmetatable({}, { __mode = "k" })
-- The tables whose some keys no script may write, rawset included (the tables of the entities): table -> keys
local guarded = setmetatable({}, { __mode = "k" })

-- A table the scripts read and cannot write: an empty proxy, so every write reaches __newindex
local function readonly(target, what)
    local proxy = {}
    protected[proxy] = true
    -- The script receives the proxy as the state of the loop, never the table itself
    local function following(_, key)
        return next(target, key)
    end
    return setmetatable(proxy, {
        __index = target,
        __newindex = function(_, key)
            error(what .. " is read-only: '" .. tostring(key) .. "' cannot be set", 2)
        end,
        __pairs = function()
            return following, proxy, nil
        end,
        __len = function()
            return #target
        end,
        __metatable = false,
    })
end

-- An argument of a draw as the integer it is, refused at the line of the script (this function, random_bounds, the
-- function of the draw, the script)
local tointeger = math.tointeger
local function draw_integer(fname, index, value)
    local number = value
    if type(value) == "string" then
        number = tonumber(value)
    end
    if type(number) ~= "number" then
        error(format("bad argument #%d to '%s' (number expected, got %s)", index, fname, type(value)), 4)
    end
    local integer = tointeger(number)
    if integer == nil then
        error(format("bad argument #%d to '%s' (number has no integer representation)", index, fname), 4)
    end
    return integer
end

-- What a draw is asked, with the rules and the messages of math.random of Lua: nil for a number from 0 to 1, else the
-- least and the greatest integer. first: the index of m in the arguments of the function; count: the arguments given
-- from there
local function random_bounds(fname, first, count, m, n)
    if count == 0 then
        return nil
    end
    if count == 1 then
        local high = draw_integer(fname, first, m)
        if high == 0 then
            return math.mininteger, math.maxinteger
        end
        if high < 1 then
            error(format("bad argument #%d to '%s' (interval is empty)", first, fname), 3)
        end
        return 1, high
    end
    if count > 2 then
        error("wrong number of arguments", 3)
    end
    local low, high = draw_integer(fname, first, m), draw_integer(fname, first + 1, n)
    if low > high then
        error(format("bad argument #%d to '%s' (interval is empty)", first + 1, fname), 3)
    end
    return low, high
end

-- The draws of the scripts come from the stream of the game (Java), never from the generator of Lua, whose seed is
-- drawn at each start: replaced in the real library, before its proxy
function math.random(...)
    local low, high = random_bounds("random", 1, select("#", ...), ...)
    if low == nil then
        return host_random_number()
    end
    return host_random_integer(low, high)
end

function math.randomseed()
    error("the seed belongs to the game: Engine.random().setSeed, or the command random seed", 2)
end

-- Everything a script reads without declaring it
local globals = {
    assert = assert, error = lua_error, getmetatable = getmetatable, ipairs = ipairs, next = next, pairs = pairs,
    pcall = pcall, rawequal = rawequal, rawget = rawget, rawlen = rawlen, select = select,
    setmetatable = setmetatable, tonumber = tonumber, tostring = tostring, type = type, xpcall = xpcall,
    math = readonly(math, "math"), string = readonly(string, "string"), table = readonly(table, "table"),
    utf8 = readonly(utf8, "utf8"),
}

-- A script that ran too long is stopped by an error (kernel.budget): no pcall of a script catches that one
local function checked(ok, ...)
    if not ok and host_exhausted() then
        error((...), 0)
    end
    if not ok then
        return false, whole((...))
    end
    return ok, ...
end

function globals.pcall(called, ...)
    return checked(pcall(called, ...))
end

function globals.xpcall(called, handler, ...)
    return checked(xpcall(called, function(message)
        if host_exhausted() then
            return message
        end
        return handler(whole(message))
    end, ...))
end

-- The value another script file returned, by its name under scripts/
globals.require = host.require

function globals.rawset(target, key, value)
    if protected[target] then
        error("this table is read-only: '" .. tostring(key) .. "' cannot be set", 2)
    end
    local keys = guarded[target]
    if keys ~= nil and keys[key] ~= nil then
        error("'" .. tostring(key) .. "' is kept by the engine: it cannot be set", 2)
    end
    return rawset(target, key, value)
end

-- print goes to the log of the engine, as one line
function globals.print(...)
    local count = select("#", ...)
    local parts = {}
    for index = 1, count do
        parts[index] = tostring((select(index, ...)))
    end
    host_print(concat(parts, "\t"))
end

-- A name that is neither a local nor in `globals`: a typo (sped = 3), caught where it is read
setmetatable(globals, {
    __index = function(_, name)
        error("undeclared global '" .. tostring(name) .. "'", 2)
    end,
})

-- The environment of every script file: empty, so a read falls on `globals` without a function call and a write
-- always fails
local env = {}
protected[env] = true
setmetatable(env, {
    __index = globals,
    __newindex = function(_, name)
        error("assignment to the global '" .. tostring(name) .. "': a script has no global, declare a local", 2)
    end,
    __metatable = false,
})

-- The environment of the code typed in the console: its globals stay for the session, its reads fall on `globals`,
-- which it cannot reach to write a global of the scripts
local console = setmetatable({}, { __index = globals, __metatable = false })

-- The names given to the functions of the engine (a sound, a clip, a signal) and their integers: a name met once is
-- one read of this table afterwards, and the engine receives an integer
local symbols = {}

-- A name met for the first time by a function of the engine, or what a script gave in place of a name: refused
-- with the words the engine uses for the other types, at the line of the script (this function, the function
-- written from the signature, the script)
local function symbol(fname, index, pname, expected, value)
    if type(value) ~= "string" then
        error(format("%s: argument %d (%s): %s expected, got %s", fname, index, pname, expected, type(value)), 3)
    end
    local integer = host_intern(value)
    symbols[value] = integer
    return integer
end

-- The entities as the functions of the engine take and return them: table -> handle while the entity is in its
-- world, filled by the glue of the entities (which also gives the table of a handle, entity_bridge); a handle given
-- is one read of this table
local entity_handles = setmetatable({}, { __mode = "k" })
local entity_bridge = {}
-- The same for the sub-objects of the components (self.sprite): sub-table -> handle of its component
local component_handles = setmetatable({}, { __mode = "k" })
local component_bridge = {}

-- What a script gave in place of an entity, refused at its line (this function, the function written from the
-- signature, the script)
local function entity_arg(fname, index, pname, expected, value)
    local removed = entity_bridge.removed
    if type(value) == "table" and removed ~= nil and removed(value) then
        error(format("%s: argument %d (%s): entity removed", fname, index, pname), 3)
    end
    error(format("%s: argument %d (%s): %s expected, got %s", fname, index, pname, expected, type(value)), 3)
end

-- What a method of the entities received as self, refused at the line of the script: a call with '.' (self:x()),
-- the table of an entity that left its world, another table
local function receiver(fname, value)
    local removed = entity_bridge.removed
    if type(value) ~= "table" then
        error(format("a method of an entity is called with ':' (%s()), got %s", fname, type(value)), 3)
    end
    if removed ~= nil and removed(value) then
        error("entity removed", 3)
    end
    error(format("%s: self is not the table of an entity", fname), 3)
end

-- What a function of a component received as its sub-object, refused at the line of the script
local function component_receiver(fname, value)
    local removed = component_bridge.removed
    if type(value) ~= "table" then
        error(format("a function of a component is called with ':' (%s()), got %s", fname, type(value)), 3)
    end
    if removed ~= nil and removed(value) then
        error("component removed", 3)
    end
    error(format("%s: self is not the sub-object of a component", fname), 3)
end

-- The table of the entity of a handle a function of the engine returns (nil: nil)
local function entity_result(handle)
    if handle == nil then
        return nil
    end
    return entity_bridge.table(handle)
end

-- The table out of a function that returns entities: the one the script gives (a plain table), else a new one
local function out_table(fname, index, value)
    if value == nil then
        return {}
    end
    if type(value) ~= "table" or getmetatable(value) ~= nil or protected[value] or guarded[value] then
        error(format("%s: argument %d (out): a plain table or nil expected, got %s", fname, index,
            type(value) == "table" and "a table of the engine" or type(value)), 3)
    end
    return value
end

-- The table out once the function of the engine wrote the handles of its entities at 1..count: their tables
-- instead, what follows emptied
local function entity_results(out, count)
    local table_of = entity_bridge.table
    for index = 1, count do
        out[index] = table_of(out[index])
    end
    for index = rawlen(out), count + 1, -1 do
        out[index] = nil
    end
    return out
end

-- A flat table a function of the engine takes (TABLE), as triples Java reads: name, kind, value (1 boolean,
-- 2 integer, 3 number, 4 string, 5 entity: its handle); anything else refused at the line of the script
local TABLE_BOOLEAN, TABLE_INTEGER, TABLE_NUMBER, TABLE_STRING, TABLE_ENTITY = 1, 2, 3, 4, 5
local math_type = math.type
local function flat_table(fname, index, pname, expected, value)
    if type(value) ~= "table" or getmetatable(value) ~= nil or protected[value] or guarded[value] then
        error(format("%s: argument %d (%s): %s expected, got %s", fname, index, pname, expected,
            type(value) == "table" and "a table of the engine" or type(value)), 3)
    end
    local flat, count = {}, 0
    for key, field in next, value do
        if type(key) ~= "string" then
            error(format("%s: argument %d (%s): the keys are names, got %s %s", fname, index, pname, type(key),
                tostring(key)), 3)
        end
        local kind
        local field_type = type(field)
        if field_type == "boolean" then
            kind = TABLE_BOOLEAN
        elseif field_type == "number" then
            kind = math_type(field) == "integer" and TABLE_INTEGER or TABLE_NUMBER
        elseif field_type == "string" then
            kind = TABLE_STRING
        else
            local handle = field_type == "table" and entity_handles[field] or nil
            if handle == nil then
                local removed = entity_bridge.removed
                if field_type == "table" and removed ~= nil and removed(field) then
                    error(format("%s: argument %d (%s): field '%s': entity removed", fname, index, pname, key), 3)
                end
                error(format("%s: argument %d (%s): field '%s': a number, a string, a boolean or an entity "
                    .. "expected (a flat table), got %s", fname, index, pname, key, field_type), 3)
            end
            kind, field = TABLE_ENTITY, handle
        end
        flat[count + 1], flat[count + 2], flat[count + 3] = key, kind, field
        count = count + 3
    end
    return flat
end

-- What the functions written from the signatures receive besides the names
local kit = {
    handles = entity_handles, entity = entity_arg, entity_result = entity_result, out_table = out_table,
    entity_results = entity_results, receiver = receiver, component_handles = component_handles,
    component_receiver = component_receiver, flat_table = flat_table,
}

local modules = {}

local kernel = {}

-- The instructions between two calls of host.tick, which counts them and raises the error of a script that ran too
-- long, at the line that was running; 0: not counted
function kernel.budget(interval)
    if interval > 0 then
        sethook(host_tick, "", interval)
    else
        sethook()
    end
end

-- A module of functions of the engine: a global of the scripts, read-only
function kernel.module(name)
    if rawget(globals, name) ~= nil then
        error("the module '" .. name .. "' has the name of a global of the scripts", 0)
    end
    local functions = {}
    modules[name] = functions
    rawset(globals, name, readonly(functions, name))
end

-- A function of a module: `fn` is the function of the engine. One that takes names or entities comes with `source`,
-- the Lua function written from its signature, which replaces each name by its integer and each entity by its
-- handle, calls `fn`, and replaces each handle it returns by the table of its entity
function kernel.bind(module, name, source, fn)
    if source then
        local chunk, message = compile(source, "=" .. module .. "." .. name, "t", {})
        if not chunk then
            error(message, 0)
        end
        fn = chunk(fn, symbols, symbol, kit)
    end
    modules[module][name] = fn
end

-- The functions of the modules written in Lua by the glue of their module, not given yet: module -> name -> true
local scripted = {}

-- A function of a module written in Lua by its glue (implement): fails until the glue gives it
function kernel.scripted(module, name)
    local names = scripted[module]
    if names == nil then
        names = {}
        scripted[module] = names
    end
    names[name] = true
    modules[module][name] = function()
        error(format("%s.%s is not available: the glue of its module did not run", module, name), 2)
    end
end

-- A function of the engine that is not in a module (a method of the entities): the Lua function written from its
-- signature, around `fn`
function kernel.wrap(name, source, fn)
    local chunk, message = compile(source, "=" .. name, "t", {})
    if not chunk then
        error(message, 0)
    end
    return chunk(fn, symbols, symbol, kit)
end

-- The message handler of every call made by the engine: the message of the error, then the stack of the script
-- (an error raised in here, the one of a script that ran too long, is handled by this function in its turn)
function kernel.handler(message)
    if type(message) ~= "string" then
        local meta = getmetatable(message)
        if type(message) == "number" or (type(meta) == "table" and meta.__tostring) then
            message = tostring(message)
        else
            message = "(error object is a " .. type(message) .. " value)"
        end
    end
    return whole(traceback(message, 2))
end

-- For a function of Java, the place of the script at this level above it, as luaL_where gives it, with the whole path
-- of its file; with a message, the whole message of an error: the place, the message, then what a tail call lost
function kernel.place(level, message)
    local at, lost = meant(2, level + 1)
    local where = ""
    if at > 0 then
        local info = getinfo(at + 1, "Sl")
        if info ~= nil and info.currentline > 0 then
            where = whole(info.short_src) .. ":" .. info.currentline .. ": "
        end
    end
    if message == nil then
        return where
    end
    return where .. message .. (lost and tail_note(at > 0) or "")
end

-- debug.getinfo for the glues: short_src is the whole path of the file
local function script_info(target, what)
    -- This function is one more level of the stack
    local info = getinfo(type(target) == "number" and target + 1 or target, what)
    if info ~= nil and info.short_src ~= nil then
        info.short_src = whole(info.short_src)
    end
    return info
end

-- A glue of the engine (a Lua file of the source of the engine that builds what the scripts see of a system, such
-- as the tables of the entities): run once with the functions of Java it receives (`host`, never seen by a script),
-- in an environment of its own that holds the primitives it needs, the raw ones included; returns what it returns
-- (the functions the engine calls). The glue of a module (module given) writes the functions the module declares
-- written in Lua with implement(name, function)
function kernel.glue(source, name, host, module)
    local glue_env = {
        assert = assert, error = error, getmetatable = getmetatable, ipairs = ipairs, next = next, pairs = pairs,
        rawequal = rawequal, rawget = rawget, rawlen = rawlen, rawset = rawset, select = select,
        setmetatable = setmetatable, tonumber = tonumber, tostring = tostring, type = type, format = format,
        math_type = math.type, tointeger = tointeger, getinfo = script_info, readonly = readonly,
        -- The arguments of a draw read as math.random reads them
        random_bounds = random_bounds,
        -- The integer of a name, as the functions of the engine that take a name receive it
        intern = function(value)
            local integer = symbols[value]
            if integer == nil then
                integer = host_intern(value)
                symbols[value] = integer
            end
            return integer
        end,
        -- A table no script may write, rawset included
        protect = function(target)
            protected[target] = true
            return target
        end,
        -- A table whose keys (a table of them) no script may write, rawset included
        guard = function(target, keys)
            guarded[target] = keys
            return target
        end,
        -- The glue of the entities: table -> handle of the entities in their world, read by the functions of the
        -- engine that take entities
        entity_handles = entity_handles,
        -- The glue of the entities gives the table of a handle and tells a table of an entity that left its world
        bridge_entities = function(table_of, removed)
            entity_bridge.table = table_of
            entity_bridge.removed = removed
        end,
        -- The same for the sub-objects of the components: sub-table -> handle, and those whose component left
        component_handles = component_handles,
        bridge_components = function(removed)
            component_bridge.removed = removed
        end,
        sort = table.sort, concat = concat,
    }
    if module ~= nil then
        glue_env.implement = function(fname, fn)
            local names = scripted[module]
            if names == nil or not names[fname] then
                error(format("%s.%s is not a function of the module written in Lua (scriptFunction)", module,
                    tostring(fname)), 2)
            end
            if type(fn) ~= "function" then
                error(format("%s.%s: a function expected, got %s", module, fname, type(fn)), 2)
            end
            names[fname] = nil
            modules[module][fname] = fn
        end
    end
    local chunk, message = compile(source, chunk_name(name), "t", glue_env)
    if not chunk then
        error(message, 0)
    end
    return chunk(host)
end

-- A script file compiled as text in the environment of the scripts: the function, or nil and the message
function kernel.compile(source, name)
    local chunk, message = compile(source, chunk_name(name), "t", env)
    return chunk, whole(message)
end

-- The function at a field of a table, or nil: never another value
function kernel.field(value, name)
    if type(value) == "table" then
        local field = value[name]
        if type(field) == "function" then
            return field
        end
    end
    return nil
end

local function describe(...)
    local count = select("#", ...)
    local parts = {}
    for index = 1, count do
        local value = select(index, ...)
        parts[index] = type(value) == "string" and format("%q", value) or tostring(value)
    end
    return concat(parts, ", ")
end

-- Code typed in the console, an expression first: true and its values as a text, or false and the message of the
-- compiler
function kernel.eval(code)
    local chunk, message = compile("return " .. code, "=lua eval", "t", console)
    if not chunk then
        chunk, message = compile(code, "=lua eval", "t", console)
    end
    if not chunk then
        return false, message
    end
    return true, describe(chunk())
end

function kernel.memory()
    return collect("count") * 1024
end

function kernel.collect()
    -- Twice: the first pass runs the finalizers, the second one frees what they held
    collect("collect")
    collect("collect")
    return collect("count") * 1024
end

return kernel
