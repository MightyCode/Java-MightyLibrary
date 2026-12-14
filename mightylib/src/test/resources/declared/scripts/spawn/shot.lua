-- Created by spawner.lua: what it read in its init
local Shot = {}

function Shot:init()
    self.speedSeen = self.props.speed
    local owner = self.props.owner
    self.ownerSeen = owner ~= nil and owner:name() or "none"
    self.tagSeen = self.tag
end

function Shot:seen()
    return self.speedSeen, self.ownerSeen, self.tagSeen
end

function Shot:readSaved()
    return self.saved.count
end

return Shot
