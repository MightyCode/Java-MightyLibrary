-- The glue of the entities: builds the table each script sees as `self`, and the methods on it. The script service
-- runs this file once in its state (kernel.glue of the prelude), with the functions of Java it calls (`host`, never
-- seen by a script); it returns the functions the engine calls (`glue`).
--
-- An entity of a script is a table found by its handle: an integer of Java, its index in the low 32 bits and its
-- generation above (never 0). The handle of a table is in `handles` until the entity leaves its world: every method
-- then fails with "entity removed", self:isAlive() is false. No method ever makes a table nor a closure: the handle
-- is read in `handles`, the names are integers (intern), the values go to Java as numbers.
--
-- The methods of the registry (moveBy, a method of a game) are Lua functions of the script service, given by Java
-- for each class of entity (fill_class): the methods of a table are those of the class of its entity. This file
-- makes the methods that take any value (send, emit, publish), isAlive, props and saved.
--
-- A component of a class declared in the registry is a sub-object of the table (self.sprite): a small table made at
-- the first read, kept for its entity, whose functions are given by Java for each declaration (fill_component);
-- dead once its component leaves ("component removed").
--
-- A script declares components for its entities (Thief.components = { body = {...} }, or a function of self.props
-- that returns that table): read by glue.declare when the entity enters its world, checked here (keys, fields and
-- their types), given to Java field by field (declareValue) then made by its reader (declareComponent).
local host = ...

local error, pairs, next, rawget, rawset, setmetatable, getmetatable, type, tostring = error, pairs, next, rawget,
    rawset, setmetatable, getmetatable, type, tostring
local format, math_type, getinfo, intern, protect, guard = format, math_type, getinfo, intern, protect, guard
local entity_handles, bridge_entities = entity_handles, bridge_entities
local component_handles, bridge_components = component_handles, bridge_components

local h_send, h_emit, h_publish = host.send, host.emit, host.publish
local h_link, h_link_at, h_saved_get, h_saved_set = host.link, host.linkAt, host.savedGet, host.savedSet
local h_class, h_fill_class = host.class, host.fillClass
local h_component, h_fill_component = host.component, host.fillComponent
local h_declare_value, h_declare_component = host.declareValue, host.declareComponent
local h_object = host.object

local INDEX_MASK = 0xFFFFFFFF

-- The kinds of the values that cross to Java, with an integer, a number and a text
local NIL, FALSE, TRUE, INTEGER, FLOAT, TEXT, ENTITY, LINK, LINKS = 0, 1, 2, 3, 4, 5, 6, 7, 8

-- Table -> handle, while the entity is in its world: the table of the prelude, read by the functions of the engine
-- that take entities
local handles = entity_handles
-- Index of the handle -> table: the one table of each entity met
local tables = {}
-- The tables of the entities that left their world (an error names them when a script gives one)
local retired = setmetatable({}, { __mode = "k" })
-- The keys of a table of an entity no script writes, rawset included: the methods, props and saved (filled below and
-- by glue.reserve), each with what it is: "method" or "field"
local RESERVED = {}
-- The methods made here, on every table: class id -> its methods (those of Java and these)
local methods = {}
local class_methods = {}

-- The handle of the entity of a method, or an error at the line of the script that called the method
local function handle_of(self)
    local handle = handles[self]
    if handle == nil then
        if type(self) ~= "table" then
            error("a method of an entity is called with ':' (self:x()), got " .. type(self), 3)
        end
        error("entity removed", 3)
    end
    return handle
end

-- The methods of the entities of a class (an id of Java): made once, Java filling them (glue.classMethod)
local function methods_of(class)
    local found = class_methods[class]
    if found == nil then
        found = {}
        for name, method in pairs(methods) do
            found[name] = method
        end
        class_methods[class] = found
        h_fill_class(class)
        protect(found)
    end
    return found
end

-- The sub-objects of the components. The names a sub-object may have: those of the declared classes and those
-- Java gives (EntityComponent.setScriptName)
local COMPONENTS = {}
-- Declaration id -> its functions, given by Java; and the metatable of its sub-objects
local component_functions = {}
local component_metas = {}
-- Table of an entity -> name -> its sub-object; sub-object -> its entity and its name
local components_by = setmetatable({}, { __mode = "k" })
local owner_of = setmetatable({}, { __mode = "k" })
local name_of_component = setmetatable({}, { __mode = "k" })
-- Index of the handle of a component -> its sub-object
local component_tables = {}
local retired_components = setmetatable({}, { __mode = "k" })

bridge_components(function(value)
    return retired_components[value] == true
end)

local function read_only(_, key)
    error(format("a sub-object of a component is read-only: '%s' cannot be set", tostring(key)), 2)
end

local function component_meta(declaration)
    local meta = component_metas[declaration]
    if meta == nil then
        local functions = {}
        component_functions[declaration] = functions
        h_fill_component(declaration)
        protect(functions)
        meta = { __index = functions, __newindex = read_only, __metatable = false }
        component_metas[declaration] = meta
    end
    return meta
end

-- The sub-object of the component of this name of an entity, made at the first read; nil for none
local function component_of(self, key)
    local kept = components_by[self]
    local found = kept ~= nil and kept[key] or nil
    if found ~= nil then
        return found
    end
    local handle = handles[self]
    if handle == nil then
        return nil
    end
    local component, declaration = h_component(handle, intern(key))
    if component == 0 then
        return nil
    end
    found = protect(setmetatable({}, component_meta(declaration)))
    component_handles[found] = component
    component_tables[component & INDEX_MASK] = found
    owner_of[found] = self
    name_of_component[found] = key
    if kept == nil then
        kept = {}
        components_by[self] = kept
    end
    kept[key] = found
    return found
end

-- The metatable of a table of an entity without script, by class id
local new_field
local bare_metas = {}
local function bare_meta(handle)
    local class = h_class(handle)
    local meta = bare_metas[class]
    if meta == nil then
        local class_table = methods_of(class)
        meta = {
            __index = function(self, key)
                local method = class_table[key]
                if method ~= nil then
                    return method
                end
                if COMPONENTS[key] ~= nil then
                    return component_of(self, key)
                end
                return nil
            end,
            __newindex = new_field,
            __metatable = false,
        }
        bare_metas[class] = meta
    end
    return meta
end

-- The table of an entity by its handle (0: nil); made the first time an entity is met, the same afterwards
local function entity_of(handle)
    if handle == 0 then
        return nil
    end
    local index = handle & INDEX_MASK
    local found = tables[index]
    if found ~= nil and handles[found] == handle then
        return found
    end
    found = guard(setmetatable({}, bare_meta(handle)), RESERVED)
    handles[found] = handle
    tables[index] = found
    return found
end

-- The functions of the engine that take or return entities convert them with these
bridge_entities(entity_of, function(value)
    return retired[value] == true
end)

-- A value of a script as it crosses to Java: kind, integer, number, text; `level` is where an error points
local function encode(value, what, level)
    local kind = type(value)
    if kind == "nil" then
        return NIL, 0, 0, nil
    elseif kind == "boolean" then
        return value and TRUE or FALSE, 0, 0, nil
    elseif kind == "number" then
        if math_type(value) == "integer" then
            return INTEGER, value, 0, nil
        end
        return FLOAT, 0, value, nil
    elseif kind == "string" then
        return TEXT, 0, 0, value
    elseif kind == "table" then
        local handle = handles[value]
        if handle ~= nil then
            return ENTITY, handle, 0, nil
        end
        if retired[value] then
            error(what .. ": entity removed", level + 1)
        end
    end
    error(format("%s: a %s cannot be given (nil, boolean, number, string or entity)", what, kind), level + 1)
end

-- A value of Java for a script
local function decode(kind, integer, number, text)
    if kind == INTEGER then
        return integer
    elseif kind == FLOAT then
        return number
    elseif kind == TEXT then
        return text
    elseif kind == TRUE then
        return true
    elseif kind == FALSE then
        return false
    elseif kind == ENTITY then
        return entity_of(integer)
    end
    return nil
end

local function name_of(value, what)
    if type(value) ~= "string" then
        error(format("%s: a name (string) expected, got %s", what, type(value)), 3)
    end
    return intern(value)
end

-- The methods made here: never a tail call to Java, so that an error of Java points to the line of the script

function methods.isAlive(self)
    return handles[self] ~= nil
end

function methods.send(self, property, signal, value)
    local handle = handle_of(self)
    local kind, integer, number, text = encode(value, "send", 2)
    return (h_send(handle, name_of(property, "send"), name_of(signal, "send"), kind, integer, number, text))
end

function methods.emit(self, signal, value)
    local handle = handle_of(self)
    local kind, integer, number, text = encode(value, "emit", 2)
    return (h_emit(handle, name_of(signal, "emit"), kind, integer, number, text))
end

function methods.publish(self, topic, value)
    local handle = handle_of(self)
    local kind, integer, number, text = encode(value, "publish", 2)
    h_publish(handle, name_of(topic, "publish"), kind, integer, number, text)
end

-- The objects of the map: self.object (the object of the entity, made at the first read) and self:objectOf(property),
-- self:objectsOf(property) (what a property of its object points at, entities or plain data of the map, made at each
-- call: a script keeps them). Java fills a table and gives it by glue.objectResult during h_object.
local object_result
local OBJECT_END, OBJECT_MADE = 0, 1

local function map_object(handle, property, index)
    object_result = nil
    local status = h_object(handle, property, index)
    local found = object_result
    object_result = nil
    return status, found
end

local function object_table(found, what)
    return readonly(found, what)
end

function methods.objectOf(self, property)
    local handle = handle_of(self)
    local name = name_of(property, "objectOf")
    local status, found = map_object(handle, name, 0)
    if status ~= OBJECT_MADE then
        return nil
    end
    return object_table(found, "self:objectOf(\"" .. property .. "\")")
end

function methods.objectsOf(self, property)
    local handle = handle_of(self)
    local name = name_of(property, "objectsOf")
    local list = {}
    local count = 0
    local index = 1
    while true do
        local status, found = map_object(handle, name, index)
        if status == OBJECT_END then
            break
        elseif status == OBJECT_MADE then
            count = count + 1
            list[count] = object_table(found, "self:objectsOf(\"" .. property .. "\")[" .. count .. "]")
        end
        index = index + 1
    end
    return readonly(list, "self:objectsOf(\"" .. property .. "\")")
end

protect(methods)

for name in pairs(methods) do
    RESERVED[name] = "method"
end
RESERVED.props = "field"
RESERVED.saved = "field"
RESERVED.object = "field"
protect(RESERVED)

-- What a key the engine keeps is, for a message
local function reserved_name(key)
    if RESERVED[key] == "method" then
        return format("a method of the entities (self:%s())", tostring(key))
    elseif RESERVED[key] == "component" then
        return format("a component (self.%s)", tostring(key))
    end
    return format("a field of the entities (self.%s)", tostring(key))
end

-- A write of a new field of an entity: never a key the engine keeps (a method, props, saved)
function new_field(self, key, value)
    if RESERVED[key] ~= nil then
        error(format("'%s' is %s: it cannot be set", tostring(key), reserved_name(key)), 2)
    end
    rawset(self, key, value)
end

-- self.props and self.saved of each table of a script: never fields of the table, so that a write reaches new_field
local props_by = setmetatable({}, { __mode = "k" })
local saved_by = setmetatable({}, { __mode = "k" })
-- self.object of each table, made at its first read (false: the entity has no object of a map)
local objects_by = setmetatable({}, { __mode = "k" })

local function object_of(self)
    local found = objects_by[self]
    if found == nil then
        local handle = handles[self]
        if handle == nil then
            error("self.object: entity removed", 3)
        end
        local status, values = map_object(handle, 0, 0)
        found = status == OBJECT_MADE and object_table(values, "self.object") or false
        objects_by[self] = found
    end
    return found or nil
end

-- The components each table declared last (glue.declare), compared at a reload (glue.componentsChanged)
local declared_by = setmetatable({}, { __mode = "k" })

-- self.props: what the object of the map gives, read-only; a link (property of type object) read at each access, a
-- list of links too: its table of entities (made once with the props, a read-only view), filled again at each access
local LINK_VALUE = {}
-- A list of links of the props -> the table of its entities
local link_lists = setmetatable({}, { __mode = "k" })

local function props_of(owner, values)
    local proxy = {}
    protect(proxy)
    local function read(key, value)
        if value == LINK_VALUE then
            local handle = handles[owner]
            if handle == nil then
                return nil
            end
            return entity_of(h_link(handle, intern(key)))
        end
        local entities = link_lists[value]
        if entities ~= nil then
            local count = 0
            local handle = handles[owner]
            if handle ~= nil then
                local name = intern(key)
                local found = h_link_at(handle, name, 1)
                while found ~= 0 do
                    count = count + 1
                    entities[count] = entity_of(found)
                    found = h_link_at(handle, name, count + 1)
                end
            end
            for index = #entities, count + 1, -1 do
                entities[index] = nil
            end
        end
        return value
    end
    local function following(_, key)
        local next_key, value = next(values, key)
        if next_key == nil then
            return nil
        end
        return next_key, read(next_key, value)
    end
    return setmetatable(proxy, {
        __index = function(_, key)
            return read(key, values[key])
        end,
        __newindex = function(_, key)
            error("self.props is read-only: '" .. tostring(key) .. "' cannot be set", 2)
        end,
        __pairs = function()
            return following, proxy, nil
        end,
        __metatable = false,
    })
end

-- self.saved: the state of the entity kept by the engine (Entity.state), written at once
local function saved_of(owner, has_map_id)
    local proxy = {}
    protect(proxy)
    local function handle(level)
        if not has_map_id then
            error("self.saved: the entity has no map id (only an entity of a map has a saved state)", level + 1)
        end
        local found = handles[owner]
        if found == nil then
            error("self.saved: entity removed", level + 1)
        end
        return found
    end
    return setmetatable(proxy, {
        __index = function(_, key)
            local owner_handle = handle(2)
            if type(key) ~= "string" then
                error("self.saved: a name (string) expected, got " .. type(key), 2)
            end
            local kind, integer, number, text = h_saved_get(owner_handle, intern(key))
            return decode(kind, integer, number, text)
        end,
        __newindex = function(_, key, value)
            local owner_handle = handle(2)
            if type(key) ~= "string" then
                error("self.saved: a name (string) expected, got " .. type(key), 2)
            end
            local kind = type(value)
            if kind == "table" or kind == "function" or kind == "userdata" or kind == "thread" then
                error(format("self.saved.%s: a %s cannot be saved (nil, boolean, number or string)", key, kind), 2)
            end
            local value_kind, integer, number, text = encode(value, "self.saved", 2)
            h_saved_set(owner_handle, intern(key), value_kind, integer, number, text)
        end,
        __metatable = false,
    })
end

local glue = {}

-- A method or a field declared in the registry ("method" or "field"): no field of a script has its name
function glue.reserve(name, kind)
    RESERVED[name] = kind
end

-- A name of a sub-object: declared (a key no script writes) or given by EntityComponent.setScriptName
function glue.componentName(name, declared)
    COMPONENTS[name] = true
    if declared then
        RESERVED[name] = "component"
    end
end

-- One function of the sub-objects of a declaration, while Java fills it (component_meta)
function glue.componentFunction(declaration, name, fn)
    rawset(component_functions[declaration], name, fn)
end

-- The component left its entity or its world: its sub-object is dead, the next read of its name looks again
function glue.releaseComponent(handle)
    local index = handle & INDEX_MASK
    local found = component_tables[index]
    if found ~= nil and component_handles[found] == handle then
        component_handles[found] = nil
        component_tables[index] = nil
        retired_components[found] = true
        local owner = owner_of[found]
        local kept = owner ~= nil and components_by[owner] or nil
        local name = name_of_component[found]
        if kept ~= nil and kept[name] == found then
            kept[name] = nil
        end
    end
end

-- One method of the entities of a class, while Java fills it (methods_of)
function glue.classMethod(class, name, method)
    rawset(class_methods[class], name, method)
end

-- The bits of the callbacks a script defines, in the order of their declaration (glue.callback)
local CALLBACKS = {}
local callback_count = 0

function glue.callback(name)
    CALLBACKS[name] = 1 << callback_count
    callback_count = callback_count + 1
end

-- A function of a script named on and an upper case letter that is no callback: a typo, most likely
local function undeclared_callbacks(script)
    local found
    for key, value in pairs(script) do
        if type(key) == "string" and type(value) == "function" and CALLBACKS[key] == nil and key:find("^on%u") then
            local info = getinfo(value, "S")
            local line = format("%s:%d: the function '%s' is not a declared callback (a typo?): it is never called "
                .. "by the engine", info.short_src, info.linedefined, key)
            found = found == nil and line or found .. "\n" .. line
        end
    end
    return found
end

-- What a script (the table its file returns) gives its entities: the bits of its callbacks, nil and the warnings of
-- the functions that look like callbacks, whether it declares components; or 0 and the message of a field that has
-- the name of a method or a field of the entities
local function check(script, file)
    if type(script) ~= "table" then
        return 0, format("%s: the script of an entity returns a table, not a %s", file, type(script))
    end
    local mask = 0
    for key, value in pairs(script) do
        if RESERVED[key] ~= nil then
            if type(value) == "function" then
                local info = getinfo(value, "S")
                return 0, format("%s:%d: the function '%s' has the name of %s", info.short_src,
                    info.linedefined, key, reserved_name(key))
            end
            return 0, format("%s: the field '%s' has the name of %s", file, tostring(key), reserved_name(key))
        end
        local bit = CALLBACKS[key]
        if bit ~= nil and type(value) == "function" then
            mask = mask | bit
        end
    end
    return mask, nil, undeclared_callbacks(script), rawget(script, "components") ~= nil
end

-- The type of the entities of a script (the table its file returns): what makes their metatables, the bits of its
-- callbacks, nothing, the warnings of the functions that look like callbacks, whether it declares components and the
-- script; or nil, 0 and the message of a field that has the name of a method or a field of the entities
function glue.type(script, file)
    local mask, failure, warnings, declares = check(script, file)
    if failure ~= nil then
        return nil, 0, failure, nil, false, nil
    end
    -- The metatables of the entities of the script and their prototypes, by class id
    return { script = script, metas = {}, prototypes = {} }, mask, nil, warnings, declares, script
end

-- Why the entities of a script would refuse this version of it, nil when they take it
function glue.refusal(script, file)
    local _, failure = check(script, file)
    return failure
end

-- A new version of the script of a type: its entities find their methods in it from now on (the metatables stay,
-- the fields of the entities too). The bits of its callbacks, nil, the warnings, whether it declares components and
-- the script; or 0 and why the version is refused (the type keeps the previous one)
function glue.rebind(script_type, script, file)
    local mask, failure, warnings, declares = check(script, file)
    if failure ~= nil then
        return 0, failure, nil, false
    end
    script_type.script = script
    for _, prototype in pairs(script_type.prototypes) do
        getmetatable(prototype).__index = script
    end
    return mask, nil, warnings, declares, script
end

-- The metatable of the entities of a type of this class: the methods first (no field of the script has their
-- names), then the script
local function meta_of(script_type, class)
    local meta = script_type.metas[class]
    if meta ~= nil then
        return meta
    end
    local prototype = {}
    for name, method in pairs(methods_of(class)) do
        prototype[name] = method
    end
    -- Pointed to the next version of the script by glue.rebind
    setmetatable(prototype, { __index = script_type.script })
    script_type.prototypes[class] = prototype
    local function index(self, key)
        if key == "props" then
            return props_by[self]
        elseif key == "saved" then
            return saved_by[self]
        elseif key == "object" then
            return object_of(self)
        end
        local value = prototype[key]
        if value ~= nil then
            return value
        end
        if COMPONENTS[key] ~= nil then
            return component_of(self, key)
        end
        return nil
    end
    meta = { __index = index, __newindex = new_field, __metatable = false }
    script_type.metas[class] = meta
    return meta
end

-- The table of an object of the map made by Java during h_object (see map_object)
function glue.objectResult(values)
    object_result = values
end

-- The values of self.props, filled by Java (glue.prop) before glue.instance
function glue.props()
    return {}
end

-- A value of self.props, or of a list of values of it (name: its index from 1); a link (LINK) or a list of links
-- (LINKS) is read at each access
function glue.prop(values, name, kind, integer, number, text)
    if kind == LINK then
        rawset(values, name, LINK_VALUE)
    elseif kind == LINKS then
        local entities = {}
        local view = readonly(entities, "self.props." .. name)
        link_lists[view] = entities
        rawset(values, name, view)
    else
        rawset(values, name, decode(kind, integer, number, text))
    end
end

-- A nested class or a list of values of self.props (name: its index from 1 in a list): its values, filled by Java,
-- seen read-only, named by what in the errors
function glue.nested(values, name, what)
    local nested = {}
    rawset(values, name, readonly(nested, what))
    return nested
end

-- The table of an entity of a script: its props, its saved state, the type of its script
function glue.instance(script_type, handle, values, has_map_id)
    local self = guard({}, RESERVED)
    props_by[self] = props_of(self, values)
    saved_by[self] = saved_of(self, has_map_id)
    setmetatable(self, meta_of(script_type, h_class(handle)))
    local index = handle & INDEX_MASK
    local previous = tables[index]
    if previous ~= nil then
        handles[previous] = nil
        retired[previous] = true
    end
    handles[self] = handle
    tables[index] = self
    return self
end

-- The table of an entity by its handle, made bare the first time
glue.entity = entity_of

-- The entity left its world: its table is no longer its, every method of the engine on it fails
function glue.release(handle)
    local index = handle & INDEX_MASK
    local found = tables[index]
    if found ~= nil and handles[found] == handle then
        handles[found] = nil
        tables[index] = nil
        retired[found] = true
    end
end

-- A signal for the callback onSignal of a script: the value and the sender as the script sees them
function glue.signal(callback, self, name, kind, integer, number, text, sender)
    callback(self, name, decode(kind, integer, number, text), entity_of(sender))
end

-- A hit for the callbacks onHit and onHitLanded: the other entity as the script sees it (nil: a hit simulated)
function glue.hit(callback, self, other, damage, attack, dx, dy)
    callback(self, entity_of(other), damage, attack, dx, dy)
end

-- The components a script may declare: name -> its index for Java, its fields in their order and their kinds; and the
-- names in the order of the indices (the order the components are made in)
local DECLARABLES = {}
local DECLARABLE_ORDER = {}
-- The kinds of the fields (EScriptFieldType)
local FIELD_NUMBER, FIELD_INTEGER, FIELD_BOOLEAN, FIELD_STRING, FIELD_STRINGS, FIELD_NUMBERS = 0, 1, 2, 3, 4, 5
local FIELD_EXPECTED = { [0] = "a number", "an integer", "a boolean", "a string", "a list of strings",
    "a list of numbers" }
local ITEM_EXPECTED = { [FIELD_STRINGS] = "a string", [FIELD_NUMBERS] = "a number" }

function glue.declarable(name, index)
    DECLARABLES[name] = { index = index, fields = {}, kinds = {} }
    DECLARABLE_ORDER[#DECLARABLE_ORDER + 1] = name
end

function glue.declarableField(name, field, kind)
    local declarable = DECLARABLES[name]
    declarable.fields[#declarable.fields + 1] = field
    declarable.kinds[field] = kind
end

-- The names of a list, for a message
local function listed(names)
    local text
    for i = 1, #names do
        text = text == nil and names[i] or text .. ", " .. names[i]
    end
    return text or "none"
end

-- Whether a value fits a kind of field (a list: its items are checked apart)
local function fits(kind, value)
    if kind == FIELD_NUMBER then
        return type(value) == "number"
    elseif kind == FIELD_INTEGER then
        return math_type(value) == "integer" or (type(value) == "number" and tointeger(value) ~= nil)
    elseif kind == FIELD_BOOLEAN then
        return type(value) == "boolean"
    elseif kind == FIELD_STRING then
        return type(value) == "string"
    end
    return type(value) == "table"
end

-- Gives a value to Java: the field, the item of a list (0 for a value), the kind, integer, number and text of Java
local function give(declarable, field, item, value)
    if type(value) == "string" then
        h_declare_value(declarable, field, item, TEXT, 0, 0.0, value)
    elseif value == true or value == false then
        h_declare_value(declarable, field, item, value and TRUE or FALSE, 0, 0.0)
    elseif math_type(value) == "integer" then
        h_declare_value(declarable, field, item, INTEGER, value, 0.0)
    else
        h_declare_value(declarable, field, item, FLOAT, 0, value)
    end
end

-- The components the script of an entity declares, made by Java before its init; an error names the file and the
-- line of components (of its function), and the key and the field at fault
function glue.declare(script_type, self, file, line)
    local components = rawget(script_type.script, "components")
    local where = line > 0 and format("%s:%d: ", file, line) or format("%s: ", file)
    if type(components) == "function" then
        local info = getinfo(components, "Su")
        where = format("%s:%d: ", info.short_src, info.linedefined)
        -- components(props, object): the object made only for a function that takes it
        if info.nparams > 1 or info.isvararg then
            components = components(props_by[self], object_of(self))
        else
            components = components(props_by[self])
        end
        if type(components) ~= "table" then
            error(format("%scomponents returns a table of components, not a %s", where, type(components)), 0)
        end
    elseif type(components) ~= "table" then
        error(format("%scomponents is a table of components or a function that returns one, not a %s", where,
            type(components)), 0)
    end

    -- Every key and field checked before a component is made
    for key, fields in pairs(components) do
        local declarable = type(key) == "string" and DECLARABLES[key] or nil
        if declarable == nil then
            error(format("%scomponents.%s: no component of this name can be declared (declarable: %s)", where,
                tostring(key), listed(DECLARABLE_ORDER)), 0)
        end
        if type(fields) ~= "table" then
            error(format("%scomponents.%s: a table of fields expected, got %s", where, key, type(fields)), 0)
        end
        for field, value in pairs(fields) do
            local kind = type(field) == "string" and declarable.kinds[field] or nil
            if kind == nil then
                error(format("%scomponents.%s.%s: unknown field (fields: %s)", where, key, tostring(field),
                    listed(declarable.fields)), 0)
            end
            if not fits(kind, value) then
                error(format("%scomponents.%s.%s: %s expected, got %s", where, key, field, FIELD_EXPECTED[kind],
                    type(value)), 0)
            end
            if kind == FIELD_STRINGS or kind == FIELD_NUMBERS then
                local count = #value
                for index, item in pairs(value) do
                    if math_type(index) ~= "integer" or index < 1 or index > count then
                        error(format("%scomponents.%s.%s: %s expected, with the keys 1, 2, 3...", where, key, field,
                            FIELD_EXPECTED[kind]), 0)
                    end
                    if type(item) ~= (kind == FIELD_STRINGS and "string" or "number") then
                        error(format("%scomponents.%s.%s[%d]: %s expected, got %s", where, key, field, index,
                            ITEM_EXPECTED[kind], type(item)), 0)
                    end
                end
            end
        end
    end

    local handle = handle_of(self)
    for _, key in ipairs(DECLARABLE_ORDER) do
        local fields = components[key]
        if fields ~= nil then
            local declarable = DECLARABLES[key]
            for position, field in ipairs(declarable.fields) do
                local value = fields[field]
                if value ~= nil then
                    local kind = declarable.kinds[field]
                    if kind == FIELD_STRINGS or kind == FIELD_NUMBERS then
                        h_declare_value(declarable.index, position - 1, 0, NIL, 0, 0.0)
                        for item = 1, #value do
                            give(declarable.index, position - 1, item, value[item])
                        end
                    else
                        give(declarable.index, position - 1, 0, value)
                    end
                end
            end
            local refused = h_declare_component(handle, declarable.index)
            if refused ~= nil then
                error(format("%scomponents.%s: %s", where, key, refused), 0)
            end
        end
    end
    declared_by[self] = components
end

-- Two values of components: the same numbers, strings and booleans at the same keys
local function same(first, second)
    if first == second then
        return true
    end
    if type(first) ~= "table" or type(second) ~= "table" then
        return false
    end
    for key, value in pairs(first) do
        if not same(value, rawget(second, key)) then
            return false
        end
    end
    for key in pairs(second) do
        if rawget(first, key) == nil then
            return false
        end
    end
    return true
end

-- The components the script of a type declares for an entity differ from those it declared (a reload): true when
-- they changed, or cannot be read (the declaration then says why)
function glue.componentsChanged(script_type, self)
    local components = rawget(script_type.script, "components")
    if type(components) == "function" then
        local read, made = pcall(components, props_by[self])
        if not read then
            return true
        end
        components = made
    end
    return not same(declared_by[self], components)
end

-- The tables of entities this glue holds (tests, commands)
function glue.count()
    local count = 0
    for _ in pairs(tables) do
        count = count + 1
    end
    return count
end

return glue
