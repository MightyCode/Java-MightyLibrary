-- A cracked wall of LuaPlatformer2D, made of tiles of the map: its object covers them. The sword of the player breaks
-- it in a few strikes: its tiles are cleared (tiles.clear), for the drawing and for the collisions, and stay so in the
-- save. The walls broken in the whole game are counted there too (module save), and kept when the room is made new.
local Wall = {}
local T = tweaks.declare {
    strikes = { 2, min = 1, max = 10, step = 1, description = "Strikes that break a wall" },
}

local LAYER, BROKEN = "Ground", "demo:walls_broken"

Wall.components = {
    -- In the category prop, as the levers: the sword of the player hits it, the enemy does not
    hurtbox = { categories = { "prop" } },
}

function Wall:init()
    self.struck = 0
end

function Wall:onHit(attacker, damage, attack, dx, dy)
    self.struck = self.struck + 1
    if self.struck < T.strikes then
        self:playSound("chime")
    else
        self:crumble()
    end
end

function Wall:crumble()
    local x = self:x() + self:width() / 2
    -- From its first tile to its last, each by its middle
    local column, top = tiles.cell(x, self:y() + 0.5)
    local _, bottom = tiles.cell(x, self:y() + self:height() - 0.5)
    for row = top, bottom do
        tiles.clear(LAYER, column, row)
        entities.effect("demoSpark", "burst", x, self:y() + (row - top) + 0.5)
    end
    self:playSound("chime")
    -- No save is played when the one of the slot can't be read
    if save.exists() then
        save.set(BROKEN, (save.get(BROKEN) or 0) + 1)
    end
    -- The room made again finds the wall broken: its object makes no entity anymore
    self:removeForGood()
end

return Wall
