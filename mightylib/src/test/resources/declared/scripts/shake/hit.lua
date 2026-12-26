local Hit = {}
Hit.components = { shake = {} }

function Hit:play(seconds, amplitudeX, amplitudeY)
    self.shake:play(seconds, amplitudeX, amplitudeY)
end

function Hit:stop()
    self.shake:stop()
end

function Hit:shaking()
    return self.shake:isActive()
end

return Hit
