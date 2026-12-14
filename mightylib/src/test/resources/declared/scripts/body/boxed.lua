local Platform = {}
Platform.components = { body = { role = "kinematic", box = { 2, 4, 6, 8 } } }

function Platform:shift(dx)
    return self.body:move(dx, 0)
end

return Platform
