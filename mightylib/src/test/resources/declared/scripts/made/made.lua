-- Made by maker.lua: what it saw in its init
local Made = {}

function Made:init()
    self.ownerAtInit = self.owner ~= nil and self.owner:name() or "none"
end

function Made:ownerSeen()
    return self.ownerAtInit
end

return Made
