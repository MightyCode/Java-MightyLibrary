-- An entity drawn by the tile of its tile object: its animation declared without set (AnimationComponentTest)
local Tiled = {}

Tiled.components = {
    animation = {},
}

function Tiled:playedClip()
    return self.animation:clip()
end

return Tiled
