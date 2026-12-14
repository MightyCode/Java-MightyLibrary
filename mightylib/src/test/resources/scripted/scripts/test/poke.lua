-- A callback of the game (onPoke, declared by ScriptComponentTest), a typo of another one
local Poke = {}

function Poke.onPoke(self, strength)
    return strength * 2
end

function Poke.onPokd(self)
end

return Poke
