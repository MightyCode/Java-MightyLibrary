-- scripts/saw.lua: a saw on the route of its object, the property Route (a list of points of the map, one of them
-- with a pause: its property Wait). No body: the saw moves itself. It counts the points it reaches.
local Saw = {}

Saw.components = {
    -- The properties RouteSpeed, RouteMode... of the object would win over these values
    route = { speed = 2, mode = "loop" },
}

function Saw:init()
    self.reached = 0
end

-- Told during the update of the saw, the point from 1
function Saw:onRoutePoint(point)
    self.reached = self.reached + 1
end

function Saw:reachedCount()
    return self.reached
end

return Saw
