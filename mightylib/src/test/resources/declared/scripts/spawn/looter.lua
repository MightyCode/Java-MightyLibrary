-- Creates in its onRemoved (ScriptSpawnTest): kept when it is destroyed, nothing while its room is removed or its
-- world cleared (the effect of an unknown set, tried then, would be an error if it were played)
local Looter = {}

function Looter:onRemoved()
    self:spawn("spawn/shot", 0, 0)
    if self.props.tryEffect then
        self:effect("nope", "puff", 0, 0)
    end
end

return Looter
