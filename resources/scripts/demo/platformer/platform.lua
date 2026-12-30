-- A platform of LuaPlatformer2D on a route of the map: the list of points of its property Route (one of them pauses
-- by its property Wait), followed by its kinematic body: the player standing on it is carried. Drawn by the tile of
-- its tile object, its body the plank at the top. The signal "power" of its lever stops it (on) or starts it again
-- (off). Its state is kept (self.saved) at each point and at each signal, and found again when the room comes back.
local Platform = {}

Platform.components = {
    animation = {},
    body = { role = "kinematic", box = { 0, 0, 1, 0.25 } },
    -- The properties Route* of the object would set it over these values
    route = { speed = 2, acceleration = 4, anchor = { 0.5, 0 } },
}

function Platform:init()
    if self.saved.progress ~= nil then
        self.route:restore(self.saved.running, self.saved.direction, self.saved.progress, self.saved.wait)
    end
end

function Platform:keep()
    self.saved.running, self.saved.direction, self.saved.progress, self.saved.wait = self.route:state()
end

function Platform:onSignal(name, value, sender)
    if name == "power" then
        if value then
            self.route:stop()
        else
            self.route:start()
        end
        self:keep()
        -- It still brakes: kept as stopped
        self.saved.running = not value
    end
end

function Platform:onRoutePoint(point)
    self:keep()
end

-- Read by the tests
function Platform:isRunning()
    return self.route:isRunning()
end

function Platform:progress()
    return self.route:progress()
end

return Platform
