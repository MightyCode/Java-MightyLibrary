-- The floor and the walls of the factory of LuaScripts2D: the tile of the property Tile over the whole object
local Ground = {}

function Ground.components(props)
    return { tiles = { set = "factoryTiles", tiles = { props.Tile } } }
end

return Ground
