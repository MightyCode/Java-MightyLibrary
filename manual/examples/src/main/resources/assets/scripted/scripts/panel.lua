-- scripts/panel.lua: a lever drawn by the tile of its tile object. No set of animations named: the tile set of the
-- object gives them (tiled/leverTiles.tsj: the clips switchOn and switchOff of its tiles, played once). It sends its
-- state to every door of its list of objects Doors.
local Panel = {}

Panel.components = {
    -- Without set: the set of the tile set, the clip of the tile of the object
    animation = {},
}

function Panel:init()
    self.on = false
    -- The end of switchOff: the lever off, still (the clip of its tile, switchOn, would play once)
    self.animation:show("switchOff", -1)
end

function Panel:onInteract(who)
    self.on = not self.on
    self.animation:play(self.on and "switchOn" or "switchOff")
    -- Every entity of the list, in its order; false when none is left
    self:send("Doors", "power", self.on)
    return true
end

-- The doors of the list still in the world, read at each access
function Panel:doorCount()
    return #self.props.Doors
end

return Panel
