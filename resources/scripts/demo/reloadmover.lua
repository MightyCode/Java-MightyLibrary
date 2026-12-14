-- A mover of LuaReload2D: goes right and left (or wraps) over a width, at a speed the debug tools change.
-- Edit this file and save it while the scene runs: the movers keep their place and their fields (self.dir,
-- self.start) and run the new code from their next update (onReload is called once for each).
local T = tweaks.declare {
    speed = { 4, min = 0, max = 20, step = 0.5, description = "Units per second" },
    width = { 10, int = true, min = 2, max = 26, description = "How far a mover goes, units" },
    mode = { "bounce", choices = { "bounce", "wrap" }, description = "Back at the end, or from the start again" },
}

-- A monitor and a button of the script, shown by the command tweak and its window (tweak window)
local updates = 0
tweaks.watch("updates", function() return updates end)
local reversed = false
tweaks.button("reverse", function() reversed = not reversed end)

local Mover = {}

function Mover:init()
    self.dir = 1
    self.start = self:x()
end

function Mover:update(dt)
    updates = updates + 1
    local dir = reversed and -self.dir or self.dir
    self:moveBy(dir * T.speed * dt, 0)
    local offset = self:x() - self.start
    if T.mode == "wrap" then
        if offset > T.width then
            self:moveBy(-T.width, 0)
        elseif offset < 0 then
            self:moveBy(T.width, 0)
        end
    elseif (offset > T.width and dir > 0) or (offset < 0 and dir < 0) then
        self.dir = -self.dir
    end
end

function Mover:onReload()
    log.info("mover reloaded at x = " .. self:x())
end

return Mover
