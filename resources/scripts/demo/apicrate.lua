-- A crate of LuaApi2D declared in Lua: pushable, so solid: whoever sees the solids pushes it (the actor, the enemy) and
-- stands on it
local Crate = {}

Crate.components = {
    body = { pushable = true },
}

return Crate
