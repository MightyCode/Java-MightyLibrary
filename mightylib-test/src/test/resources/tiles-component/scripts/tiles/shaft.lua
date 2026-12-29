-- A shaft of two tiles that are not neighbors, repeated down
local Shaft = {}
Shaft.components = { tiles = { set = "kitTiles", tiles = { 1, 3 } }, flash = {} }

function Shaft:cutBelow(bottom)
    self.tiles:cutTo(nil, nil, nil, bottom)
end

function Shaft:cutAll(left, top, right, bottom)
    self.tiles:cutTo(left, top, right, bottom)
end

function Shaft:whole()
    self.tiles:cutTo()
end

function Shaft:show(visible)
    self.tiles:setVisible(visible)
    return self.tiles:isVisible()
end

function Shaft:resize(width, height, x, y)
    self.tiles:setSize(width, height)
    self.tiles:setOffset(x, y)
end

function Shaft:whiten()
    self.flash:play("#ffffff", 1)
end

return Shaft
