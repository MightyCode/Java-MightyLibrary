# Saves of a game

What the player finds again when they come back: their games, one file each, in the folder of the player.
[[api:GameSaves]], given by `engine().saves()`, keeps the slots, the save played and what may happen to a file (a crash
in the middle of a write, a version of the game that came later, a mod taken out). Your game decides what to keep and
when to write. What the player chooses in the options is not there: a new game does not give the default volume back
([Options of the player](player-options.md)).

## Play a save, change it, write it

[[example:PotionShop#play]]

`saves.write()` then writes the save played in its slot. The file is written by a worker and the version before stays
next to it: a file damaged by a crash gives back that version ([[api:ESaveState#BACKUP|BACKUP]]) instead of an empty
game.

[[api:GameSaves#load(String)|load]] never gives an empty save in place of one it can't read, and
[[api:GameSaves#create|create]] refuses a slot that holds something: an empty save would be written over the real one.
Tell the player what the state says, and call [[api:GameSaves#delete|delete]] only when they agree.

| State | What to do |
|---|---|
| `VALID` | play |
| `BACKUP` | play, and tell the player it is the version before the last write |
| `ABSENT` | `create` a new game |
| `DAMAGED` | neither the file nor its copy can be read |
| `TOO_RECENT` | written by a later version of the game or of a mod: to be updated |
| `FAILED` | the code of the game or of a mod failed, the file is intact: a fixed version will read it |

## What a save holds

A [[api:GameSave]] is made of parts written together, never one without the others:

- `save.states()`: what the entities of the rooms remember, and the tiles changed ([Entities](entities.md));
- `save.section("mygame")`: what belongs to your game, under the namespace of its plugin. Each mod has its own section;
- `save.summary()`: what a menu shows ([below](#the-menu-of-the-saves)).

A counter, a name, a flag are `values()` of the section. A list or an inventory is a [[api:SavedObject]], a Java object
that your game makes, reads and writes as JSON:

[[example:PotionShop#object]]

The plugin declares it, so that a save it can't read is refused by `load`, and not in the middle of a game:

[[example:PotionShop#plugin]]

`save.get(Shelf.SAVED)` gives the same object each time, and each write takes it as it is. There is no "changed" to
signal: one forgotten would lose what the player did, without a word. `save.has(Shelf.SAVED)` tells whether a save
keeps the object and makes nothing, to know a save of your game among others.

## When to write

Write when your game decides: a room entered, a day finished, a button. What lives only in your scene, such as the
position of the player, goes in the save from [[api:Scene#onSaving|onSaving]], called before each write.

With [[api:GameSaves#setWriteOnExit|setWriteOnExit(true)]], the save played is also written when the game stops, but
not after a failure of the game, nor when your code calls `System.exit`. After a failure, what the save holds may be
half changed: a [[api:GameSaves#write()|write]] asked by the `unload` of a scene is refused too, with a warning.

A game where the player decides alone when to save writes the one of the exit in a slot apart, one by game:

[[example:SaveMenu#exit]]

The text of the file is made and checked on the main thread. A few thousand states of entities take several
milliseconds, twenty thousand more than a frame: write those at a calm moment.

## The menu of the saves

The summary is read without the rest of the save. The engine fills its date, its time played and the version of the
game; the rest is yours:

[[example:SaveMenu#summary]]

[[api:GameSaves#readList()|readList]] gives a [[api:SlotList]] at once, that the workers fill: the menu is there from its
first frame, whatever the number of saves.

[[example:SaveMenu#list]]

When games of several kinds share the folder, or when the slots of the exit are not for the menu,
[[api:GameSaves#readList(Predicate<String>)|readList(filter)]] reads those whose name is accepted only.

"Continue" plays the last one written:

[[example:SaveMenu#continue]]

A new game takes a free slot. The name of a slot is one of a file, in lower case; the title written by the player goes
in the summary.

[[example:SaveMenu#new]]

A game deleted can't be taken back: ask before, with a [confirmation](screens.md#a-pause-in-one-line).

[[example:SaveMenu#delete]]

A list does not follow the disk: ask for another one after a write or a deletion.

## A new version of the game

As long as no player has your game, change what you like. Once a version is published, its saves must be read by the next
ones. When what you keep changes its form, count one more `version`, and convert the saves of the version before:

[[example:PotionShop#upgrade]]

A step receives data, never your classes: those of the old version are gone, and those of today will change. Keep every
step: a save of the version 1 goes through all of them, one after the other. A step that throws refuses the save, and
its file stays as it is.

The file as it was before a conversion is kept at the first write over it.
[[api:GameSaves#restoreOriginal|restoreOriginal]] gives it back, if the conversion turns out to be wrong.

For each version you publish, keep a real file it wrote in your tests, and never change it.
[[api:TestEngine#readSave|readSave]] of the test kit reads it as your game would:

[[example:PotionShopTest#published]]

## A mod taken out

A player takes a mod out, plays, then puts it back. The section of the mod waits in the file, untouched, and the engine
converts it at its return if the mod changed in between. A menu can name the mods that left something in a save, by
[[api:SlotEntry#missingPlugins|missingPlugins()]], as the lines above do;
[[api:SaveResult#missingPlugins|SaveResult]] has it too, to ask before playing.

What a mod left in *your* objects is up to you: a potion it added is on your shelf. Two rules keep it:

- **name things by identifier** (`winter_mod:frost`), never by a number or an enum: an [[api:Identifier]] says which mod
  it comes from, and stays right when the list changes;
- **keep what you don't know**: read it, don't use it, write it again.

[[example:PotionShop#unknown]]

The frost potions can't be sold without their mod, and are on the shelf again once it is back.

## What belongs to no save

The levels won, the best times, a history: a new game does not take them back. Keep them in a file of their own, with
[[api:PlayerData#jsonFile|jsonFile]]:

[[example:LevelProgress#progress]]

A [[api:JsonFile]] is protected as a save is: the version before the last write stays next to it, and is read when the
file is damaged. The engine writes the number of your format in it. When what you keep changes its form, count one more
and convert what you read, as above; a file without number is of the format 1.

A file written by a later version of your game, or that the system refuses to read, gives nothing and is *locked*: the
game starts empty and writes nothing over it, because what it holds would be lost. A warning says so in the log, and
[[api:JsonFile#isLocked|isLocked()]] lets you tell the player that this run is not kept.

## See your saves

In the [debug console](../getting-started/debug-console.md):

| Command | Shows |
|---|---|
| `saves` | the save played, its slot, what happens at the exit |
| `saves list` | each slot, its state, its summary, the mods it misses |
| `saves show slot1` | the whole content of a slot |
| `saves write` / `saves delete slot1` | writes the save played, deletes a slot |
| `saves restore slot1` | the file from before a conversion is the save again |

## See also

- [Entities](entities.md): what a room remembers, the tiles changed.
- [Screens over a scene](screens.md): the menu, its confirmation.
- [Options of the player](player-options.md): what is kept for all the games of a player.
- [Achievements](achievements.md): what the player has done once, in any of their games.
- [Random draws](random.md): the state of a stream in a save, to give the same draws after a reading.
