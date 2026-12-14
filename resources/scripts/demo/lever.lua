-- A lever of the scene LuaEntities2D: pulled by the game (ScriptComponent.call("pull")), it sends "power" to the
-- door of its property target. Kind "toggle" switches each time, Kind "once" stays on. Its state is in self.saved:
-- found again when the scene comes back, without sending anything.
local Lever = {}

function Lever.init(self)
    self.on = self.saved.on or false
end

-- True when the lever moved
function Lever.pull(self)
    if self.props.Kind == "once" and self.on then
        return false
    end
    self.on = not self.on
    self.saved.on = self.on
    self:send("target", "power", self.on)
    return true
end

return Lever
