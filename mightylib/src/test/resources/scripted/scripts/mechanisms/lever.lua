-- A lever (ScriptComponentTest): toggles its door (Kind "toggle") or opens it once (Kind "once"); kept in self.saved
local Lever = {}

function Lever.init(self)
    self.on = self.saved.on or false
end

-- Called by the game (ScriptComponent.call("pull")): true when the lever moved
function Lever.pull(self)
    if self.props.Kind == "once" and self.on then
        return false
    end
    self.on = not self.on
    self.saved.on = self.on
    self:send("target", "power", self.on)
    return true
end

function Lever.target(self)
    return self.props.target
end

return Lever
