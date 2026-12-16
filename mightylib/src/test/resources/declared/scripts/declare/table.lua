-- Every kind of field, in a table: the marker is a sub-object already in init
local Thing = {}

Thing.components = {
    marker = { count = 3, scale = 1.5, on = true, label = "hi", tags = { "a", "b" }, box = { 1, 2.5, 3, 4 } },
}

function Thing:init()
    self.seen = self.marker:count()
end

function Thing:seenCount()
    return self.seen
end

return Thing
