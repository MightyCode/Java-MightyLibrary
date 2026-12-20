-- Every field of the cutout of the engine, read and changed by the script
local Stone = {}
Stone.components = {
    cutout = { radius = 3, offset = { 0.5, -1 }, enabled = false },
}

function Stone:open(radius)
    self.cutout:setEnabled(true)
    self.cutout:setRadius(radius)
    return self.cutout:radius(), self.cutout:isEnabled()
end

function Stone:probe(x, y)
    return self.cutout:contains(x, y), self.cutout:overlaps(x, y, 0.5, 0.5)
end

return Stone
