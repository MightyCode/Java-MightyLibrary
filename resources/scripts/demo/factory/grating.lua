-- A grating of LuaScripts2D: a pattern of two by two tiles, one of them empty (the floor is seen), repeated both ways
local Grating = {}

Grating.components = {
    tiles = { set = "factoryTiles", columns = 2, tiles = { 3, 4, 4, -1 } },
}

return Grating
