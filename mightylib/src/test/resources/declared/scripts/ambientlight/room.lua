-- Every field of the ambient light of the engine, changed by the script
local Room = {}
Room.components = {
    ambientLight = { color = "#102030", offset = { 0.5, -1 }, size = { 6, 3 }, rotation = 90, order = -2,
        edgeFade = { 0, 1, 2.5, 3 }, enabled = false },
}

function Room:lamp(on)
    self.ambientLight:setEnabled(not on)
    return self.ambientLight:isEnabled()
end

function Room:color(color)
    self.ambientLight:setColor(color)
    return self.ambientLight:color()
end

function Room:turn(degrees)
    self.ambientLight:setRotation(degrees)
    return self.ambientLight:rotation()
end

function Room:order(order)
    self.ambientLight:setOrder(order)
    return self.ambientLight:order()
end

function Room:fade(left, top, right, bottom)
    self.ambientLight:setEdgeFade(left, top, right, bottom)
    return self.ambientLight:edgeFade()
end

function Room:halfFade()
    self.ambientLight:setEdgeFade(1, 2)
end

return Room
