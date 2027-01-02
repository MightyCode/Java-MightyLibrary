# Achievements

What the player has done once and for all: a first win, a hundred games, a boss beaten without a scratch. Your game
declares its achievements; the engine unlocks them, keeps them from a run to the next, tells the player and lists them.
They belong to the player, not to [a save](saves.md): a game deleted or started again takes none of them back.

## Declare them, unlock one

An [[api:Achievement]] is a constant, next to the code that knows about it:

[[example:PlayerAchievements#declare]]

The plugin of your game registers them, in the order of the list:

[[example:PlayerAchievements#register]]

Then unlock the first kind where it happens:

[[example:PlayerAchievements#unlock]]

That is all: it is written at once, and a notice comes in a corner of the window.

## Three ways to unlock

| Declared by | Unlocked | For |
|---|---|---|
| `Achievement.of` | by your code, with [[api:EngineAchievements#unlock\|unlock]] | one place of the game: a door, the end of a chapter |
| `Achievement.counted` | when a counter reaches a number | ten wins, a thousand coins |
| `Achievement.when` | when a fact answers a condition | a win *without a card left*, a boss beaten *in less than a minute* |

### Count

A [[api:PlayerCounter]] only goes up, over all the games of the player. Several achievements wait for the same one, and
an achievement added in your next version counts the past: it is unlocked at the start when the number is reached
already.

`engine.achievements().add(WINS, 1)` counts one more; [[api:EngineAchievements#raise|raise]] gives a whole value, kept
when it is higher: the best score, the number of rooms found. A counter can also count a fact by itself, as `WINS` does
above.

### Tell a fact

A [[api:GameFact]] is something that happens in your game, with what is known then:

[[example:PlayerAchievements#fact]]

Your game tells it once, where it happens, without a word about the achievements:

[[example:PlayerAchievements#tell]]

Each achievement says which case it waits for. The conditions stay out of the code of the game, and a mod adds an
achievement on `GAME_OVER` without changing anything in it.

What is true of one game only, its time or its deaths, is counted by your game in its save, and comes with the fact.

## Hide one

[[api:Achievement#hidden|hidden()]] keeps the name and the description of an achievement out of the list until it is
unlocked, when they would tell too much of the story.

## When the player cheats

[[api:EngineAchievements#setSuspended|setSuspended(true)]] stops everything: nothing is unlocked nor counted. The engine
never does it by itself; your game decides what is a cheat, a training or a demo. Keep the mark in the save of the game,
so that it is still there when the player comes back:

[[example:PlayerAchievements#cheat]]

## The notice and the list

The notice shows the icon, a title and the name for four seconds, one achievement at a time, over the screens and the
scenes. The list is a [screen](screens.md) to open from your menus: what is unlocked and when, how far the others are.

[[example:PlayerAchievements#list]]

Both take the look of your game in its plugin:

[[example:PlayerAchievements#look]]

For another notice, write an [[api:IAchievementNotices]] and give it the same way; for another list, a screen of yours
that reads [[api:EngineAchievements#list|list()]], [[api:EngineAchievements#isUnlocked|isUnlocked]],
[[api:EngineAchievements#unlockedAt|unlockedAt]] and [[api:EngineAchievements#progress|progress]].

## In a script

A Lua script unlocks, counts and reads by identifier:

```lua
achievements.unlock("cards:bluff")
achievements.add("cards:wins", 1)
if achievements.isUnlocked("cards:ten_wins") and achievements.value("cards:wins") > 20 then
    self:say("You again?")
end
```

An achievement or a counter that nobody declares is an error at the line of the call. The facts are told in Java.

## Where they are kept

In the folder of the player, `achievements/cards.json`: one file per plugin, [protected](saves.md#what-belongs-to-no-save)
as the saves are. What is unlocked is written at once; a counter alone, ten seconds later at most, when the scene changes
and at the exit. The entries of a mod taken out stay there for its return.

Change an identifier after your game is out, and the players lose the achievement, unless you give its former name with
[[api:Achievement#formerly|formerly]].

During [a replay](replays.md), the achievements are those of the recorded run, and nothing is unlocked for good.

## Send them to a platform

[[api:AchievementsSection#onUnlocked|onUnlocked]] calls your code after each one. A plugin for a shop reads
[[api:EngineAchievements#list|list()]] when the game starts, sends what is unlocked already, then listens. It turns the
notice of the engine off when the platform shows its own:
`engine.service(EngineServices.ACHIEVEMENT_NOTICES).setShown(false)`.

## See and test

| Command | Effect |
|---|---|
| `achievement list` | every achievement and its state, then the counters |
| `achievement unlock cards:bluff` | unlocks one, as your game does |
| `achievement add cards:wins 9` | counts |
| `achievement reset cards:bluff`, `achievement reset --all` | forgets one, or everything |
| `achievement suspend on` | nothing counts any more, until `off` |

Two engines on the same folder are two runs of the game:

[[example:PlayerAchievementsTest#test]]

## See also

- [Saves of a game](saves.md): what belongs to one game.
- [Options of the player](player-options.md): what the player chooses, kept the same way.
- [Screens over a scene](screens.md): open the list from the pause.
- [Entity scripts](entity-scripts.md): the other modules of Lua.
- [Demo scenes](../reference/demo-scenes.md): `SaveSlots2D`, each way to unlock; `Greenhouse2D`, those of a small game.
