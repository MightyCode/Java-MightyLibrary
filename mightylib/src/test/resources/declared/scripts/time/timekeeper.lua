-- The module time from a script (ScriptTimeModuleTest): read the clocks, pause, slow down, freeze on a hit
local Keeper = {}

function Keeper:read()
    return time.now(), time.delta(), time.real(), time.scale(), time.isPaused(), time.isFrozen()
end

function Keeper:pauseGame()
    time.pause()
end

function Keeper:resumeGame()
    time.resume()
end

function Keeper:slow(scale)
    time.setScale(scale)
end

function Keeper:freezeFor(seconds)
    time.freeze(seconds)
end

-- Hit: a short stop of the game
function Keeper:onSignal(name, value, sender)
    if name == "hit" then
        time.freeze(0.1)
    end
end

return Keeper
