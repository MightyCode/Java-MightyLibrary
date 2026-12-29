-- A bridge as long as its object: the tile 0 at its left end, the tile 2 at its right end, the tile 1 between them
local Bridge = {}

Bridge.components = {
    tiles = { set = "marshTiles", tiles = { 0, 1, 2 }, borders = { 1, 0, 1, 0 } },
    body = { role = "kinematic", oneWay = true },
}

return Bridge
