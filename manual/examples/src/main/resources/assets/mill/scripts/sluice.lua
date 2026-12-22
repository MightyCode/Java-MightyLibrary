-- Opened and closed by the miller: a short sound from where it is, lower when it closes
local Sluice = {}

function Sluice:init()
    self.open = false
end

function Sluice:toggle()
    self.open = not self.open
    self:playSound("sluice", 0.8, self.open and 1 or 0.7)
    self:send("Mill", "power", self.open)
end

return Sluice
