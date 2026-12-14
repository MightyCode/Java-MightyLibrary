-- The components made by a function of the properties of the object
local Thing = {}

Thing.components = function(props)
    return { marker = { count = props.Count + 1, tags = {} } }
end

return Thing
