-- The door of LuaPlatformer2D, the form a game copies. The signal "power" of its lever opens or closes it: it plays
-- its transition, a puff of smoke at the event of the clip, then lets the player through once open (its body leaves
-- the physics) and blocks again as soon as it closes. At the end of a transition it says so on the topic of its
-- property Topic (whoever listens: the enemy). Property CloseAfter: seconds before it closes by itself, 0 for never.
-- With the property Saved it is found again open or closed without reactivation (init poses it, nothing announced).
local Door = {}

Door.components = {
    body = { role = "kinematic" },
    animation = { set = "demoDoor", clip = "closed" },
}

function Door:init()
    self.open = self.props.Saved and self.saved.open or false
    self.body:setSolid(not self.open)
    self.animation:show(self.open and "open" or "closed")
end

function Door:onSignal(name, value, sender)
    if name == "power" then
        self:setOpen(value)
    end
end

function Door:setOpen(open)
    if open == self.open then
        return
    end
    self.open = open
    if self.props.Saved then
        self.saved.open = open
    end
    if open then
        self.animation:play("opening")
        camera.shake(0.25, 0.08)
        if self.props.CloseAfter > 0 then
            self:after(self.props.CloseAfter, "shut")
        end
    else
        self:cancel("shut")
        self.body:setSolid(true)
        self.animation:play("closing")
    end
end

function Door:shut()
    self:setOpen(false)
end

function Door:onAnimationEvent(name, frame)
    if name == "smoke" then
        local x, y, width, height = self.animation:box("gap")
        if x ~= nil then
            entities.effect("demoSmoke", "puff", x + width / 2, y + height)
        end
    end
end

function Door:onAnimationEnd(clip)
    if clip == "opening" then
        self.animation:show("open")
        self.body:setSolid(false)
        self:announce()
    elseif clip == "closing" then
        self.animation:show("closed")
        self:announce()
    end
end

-- The end of a transition, on the topic of the door
function Door:announce()
    if self.props.Topic ~= "" then
        self:publish(self.props.Topic, self.open)
    end
end

function Door:isOpen()
    return self.open
end

return Door
