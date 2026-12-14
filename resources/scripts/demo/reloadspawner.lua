-- The spawner of LuaReload2D: the command demo:addmover asks for movers, the spawner makes them at its next update
-- (a command runs outside of any entity: the entity creates them).
local pending = 0
local row = 0

commands.declare {
    name = "addmover",
    level = "cheat",
    description = "Adds movers to the scene LuaReload2D",
    args = { { "count", "int", optional = true, description = "How many, 1 by default" } },
    run = function(args, out)
        local count = args.count or 1
        pending = pending + count
        out.message = count .. " mover(s) asked"
        out.data.pending = pending
    end,
}

local Spawner = {}

function Spawner:update(dt)
    while pending > 0 do
        pending = pending - 1
        row = (row + 1) % 6
        self:spawn("demo/reloadmover", 0, row * 1.5)
    end
end

return Spawner
