-- A walker of the ground: turns back at a wall, a closed door and an edge
local Crawler = {}

Crawler.components = { body = { categories = { "enemy" }, cornerCorrection = 3, maxFallSpeed = 90 } }

function Crawler:init()
    self.side = "right"
    self.turns = 0
end

function Crawler:update(dt)
    local body = self.body
    if not body:isOnGround() then
        return
    end
    if body:isOnWall(self.side) or not body:hasGroundAhead(self.side) then
        self.side = self.side == "right" and "left" or "right"
        self.turns = self.turns + 1
    end
    local _, vy = body:velocity()
    body:setVelocity(self.side == "right" and 60 or -60, vy)
end

function Crawler:contacts()
    return self.body:isOnWall(), self.body:isOnWall("left"), self.body:isOnWall("right"), self.body:isOnCeiling()
end

function Crawler:ask(side)
    return self.body:hasGroundAhead(side)
end

function Crawler:turned()
    return self.turns
end

return Crawler
