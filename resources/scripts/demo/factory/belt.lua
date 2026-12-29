-- A conveyor belt of LuaScripts2D: its two ends stay, its middle is repeated to the width of its object
local Belt = {}

Belt.components = {
    tiles = { set = "factoryTiles", tiles = { 0, 1, 2 }, borders = { 1, 0, 1, 0 } },
}

return Belt
