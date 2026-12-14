-- The door of LuaAnimations2D: opened by the lever, it closes by itself after a while (self:after, a wait by the name
-- of a method), a puff of smoke in the gap of the frame that sends the event smoke
local Door = {}

local STAYS_OPEN = 3

Door.components = {
    animation = { set = "demoDoor", clip = "closed" },
}

function Door:init()
    self.open = false
end

function Door:toggle(open)
    if open == self.open then
        return
    end
    self.open = open
    if open then
        self.animation:play("opening")
    else
        self:cancel("shut")
        self.animation:play("closing")
    end
end

function Door:shut()
    self:toggle(false)
end

function Door:onAnimationEvent(name, frame)
    if name == "smoke" then
        local x, y, width, height = self.animation:box("gap")
        entities.effect("demoSmoke", "puff", x + width / 2, y + height)
    end
end

function Door:onAnimationEnd(clip)
    if clip == "opening" then
        self.animation:play("open")
        self:after(STAYS_OPEN, "shut")
    elseif clip == "closing" then
        self.animation:play("closed")
    end
end

function Door:isOpen()
    return self.open
end

return Door
