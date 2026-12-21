-- A shadow depth finite as a number of Lua but infinite as the float of the light
local Light = {}
Light.components = { light = { radius = 1, shadowDepth = 1e39 } }
return Light
