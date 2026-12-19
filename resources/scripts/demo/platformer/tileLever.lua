-- A lever of LuaPlatformer2D drawn by the tile of its tile object: no set of animations named, the tile set of the
-- object gives them (leverTiles.tsj: its tile switchOn, then switchOff, each played once, read from the properties
-- clip and repeat of the tiles in Tiled). The player pulls it (onInteract, a callback of the demo); it sends its state
-- to every door of its list of objects Doors.
local TileLever = {}

TileLever.components = {
    animation = {},
}

function TileLever:init()
    self.on = false
    -- The first frame of switchOn: the lever off, still
    self.animation:show("switchOn", 0)
end

function TileLever:onInteract(who)
    self.on = not self.on
    self.animation:play(self.on and "switchOn" or "switchOff")
    sound.play("chime")
    self:send("Doors", "power", self.on)
    return true
end

function TileLever:isOn()
    return self.on
end

return TileLever
