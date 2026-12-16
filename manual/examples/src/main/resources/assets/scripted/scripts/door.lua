-- scripts/door.lua: a door, opened and closed by the signal "power". It plays its transition, then says so on the
-- topic of its property Topic. With Saved, it is found again open or closed, posed without its transition.
local Door = {}

Door.components = {
    animation = { set = "door", clip = "closed" },
}

function Door:init()
    self.open = self.props.Saved and self.saved.open or false
    self.animation:show(self.open and "open" or "closed")
end

function Door:onSignal(name, value, sender)
    if name == "power" and value ~= self.open then
        self.open = value
        if self.props.Saved then
            self.saved.open = value
        end
        self.animation:play(value and "opening" or "closing")
    end
end

-- The transition is over: whoever listens to the topic learns it
function Door:onAnimationEnd(clip)
    self.animation:show(self.open and "open" or "closed")
    if self.props.Topic ~= "" then
        self:publish(self.props.Topic, self.open)
    end
end

-- Read by the game
function Door:isOpen()
    return self.open
end

return Door
