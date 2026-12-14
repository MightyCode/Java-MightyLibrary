local Thing = {}
Thing.components = { body = {} }

function Thing:see(name)
    self.body:setMask(name, true)
end

return Thing
