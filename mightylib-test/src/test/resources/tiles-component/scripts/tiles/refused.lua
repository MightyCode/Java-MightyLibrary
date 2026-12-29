-- Its tiles are made, then its animation is refused: nothing may be left of their renderer
local Refused = {}
Refused.components = {
    tiles = { set = "kitTiles", tiles = { 1, 3 } },
    animation = { set = "kitTiles", clip = "noSuchClip" },
}

return Refused
