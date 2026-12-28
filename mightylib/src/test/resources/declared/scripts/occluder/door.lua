-- Every field of the occluder of the engine, opened and closed by the script
local Door = {}
Door.components = {
    occluder = { offset = { 0.5, -1 }, size = { 1, 3 }, rotation = 90, enabled = false },
}

function Door:open(opened)
    self.occluder:setEnabled(not opened)
    return self.occluder:isEnabled()
end

function Door:turn(degrees)
    self.occluder:setRotation(degrees)
    return self.occluder:rotation()
end

return Door
