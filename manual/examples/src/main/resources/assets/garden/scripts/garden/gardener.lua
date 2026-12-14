-- A gardener that plants sprinklers on demand. The command garden:plant asks for them and the gardener plants them
-- at its next update: a command runs outside of any entity
local asked = 0

commands.declare {
    name = "plant",
    level = "cheat",
    description = "Plants sprinklers next to the gardener",
    args = { { "count", "int", optional = true, description = "How many, 1 by default" } },
    sub = {
        cancel = {
            description = "Forgets the sprinklers asked and not planted yet",
            run = function(args, out)
                out.message = asked .. " sprinkler(s) forgotten"
                asked = 0
            end,
        },
    },
    run = function(args, out)
        local count = args.count or 1
        asked = asked + count
        out.message = count .. " sprinkler(s) asked"
        out.data.asked = asked
    end,
}

local Gardener = {}

function Gardener:update(dt)
    while asked > 0 do
        asked = asked - 1
        self:spawn("garden/sprinkler", 1, 0)
    end
end

return Gardener
