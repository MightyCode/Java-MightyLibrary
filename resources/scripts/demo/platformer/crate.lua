-- A crate of LuaPlatformer2D declared in Lua: pushable, so solid: whoever sees the solids pushes it (the player) and
-- stands on it
local Crate = {}

Crate.components = {
    body = { pushable = true },
}

return Crate
