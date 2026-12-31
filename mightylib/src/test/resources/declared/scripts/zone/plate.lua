-- A pressure plate: writes who enters and exits, reads and changes its zone
local Plate = {}
Plate.components = {
    zone = { box = { -2, 0, 20, 8 }, detects = { "actor", "solid" } },
}

local function add(self, text) self.told = (self.told or "") .. text .. ";" end

function Plate:onZoneEnter(other) add(self, "+" .. other:name()) end

function Plate:onZoneExit(other) add(self, "-" .. (other and other:name() or "nil")) end

function Plate:take()
    local told = self.told or ""
    self.told = nil
    return told
end

function Plate:read(other)
    local names = ""
    for _, entity in ipairs(self.zone:entities()) do names = names .. entity:name() .. " " end
    return names, self.zone:count(), self.zone:contains(other), self.zone:isEnabled()
end

function Plate:switch(enabled) self.zone:setEnabled(enabled) end

function Plate:box(x, y, width, height) self.zone:setBox(x, y, width, height) end

return Plate
