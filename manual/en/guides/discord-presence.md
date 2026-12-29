# Show the game on Discord

Discord shows what a player is doing on their profile: the name of the game, a line or two of details, the time
elapsed, images, the size of a party. Add the Discord plugin with the identifier of your Discord application, then set
an *activity* from your scenes: the engine talks to the Discord client running on the player's computer, in the
background. When Discord is not running, nothing fails and nothing is shown; the engine tries again quietly.

## Add the plugin

[[example:DiscordPresence#config]]

[[api:DiscordPlugin]] takes the identifier of your application. Create the application on the Developer Portal of
Discord (`https://discord.com/developers/applications`): its name is the name shown on the profiles ("Playing
*name*"), and its *Application ID* is the number to give. This identifier is public, it is no secret; the other keys
of the portal are not needed. Upload the images of your activities under *Rich Presence*, *Art Assets*: you name an
image there by its key.

Without the plugin, nothing of Discord runs: no thread, no connection.

## Set the activity of a scene

[[example:DiscordPresence#scene]]

[[api:DiscordPlugin#service|DiscordPlugin.service]] gives the service of the engine, or `null` when the game runs
without the plugin, so the scene works either way. A [[api:DiscordActivity]] is immutable, made by its builder:

| Builder | Shown by Discord |
|---|---|
| `details(text)`, `state(text)` | the first and second lines, 2 to 128 characters |
| `type(EActivityType)` | the verb: *Playing* (default), *Listening to*, *Watching*, *Competing in* |
| `startedAt(instant)`, `startNow()` | the time elapsed since then; `endsAt(instant)`: the time left |
| `largeImage(key, text)`, `smallImage(key, text)` | an image of the application (or an URL), its text on hover; the small one sits on a corner of the large one |
| `party(id, size, max)` | "2 of 4" |
| `button(label, url)` | up to two buttons that open a page |

`build()` checks the limits of Discord and throws an `IllegalArgumentException` that names the field: a mistake shows
when you write it, not on the profile of a player. Times are wall-clock times (`Instant`), not the time of the game:
Discord counts real seconds, even while the game is paused.

Call [[api:IDiscordService#setActivity|setActivity]] from any thread, as often as you like: it never blocks. Discord
accepts about five updates per 20 seconds, so the engine sends at most one activity every 4 seconds
([[api:DiscordPlugin#withMinInterval|withMinInterval]]) and merges the changes in between: the last one wins. Set a
start time once (when the level starts) and keep it in the activities that follow, otherwise the elapsed time starts
again at each change. [[api:IDiscordService#clearActivity|clearActivity]] shows nothing for the game;
[[api:DiscordPlugin#withStartActivity|withStartActivity]] gives the activity shown before any scene sets one.

## Let the player turn it off

Some players do not want to show what they play. Read their choice from your options and give it to
[[api:IDiscordService#setEnabled|setEnabled]]: `false` clears the activity and disconnects from Discord, `true`
connects again and sends the current activity. Keep the choice in the player's data: the engine does not save it.

The game connects to Discord at its first tick, once the effects of the options are applied: when the effect of your
option gives `false` at the start, nothing is ever sent, not even the start activity.

## Where it stands

[[api:IDiscordService#state|state]] gives an [[api:EDiscordState]]:

- `CONNECTED`: the activity is on the profile;
- `CONNECTING`: the engine looks for Discord or waits for its answer;
- `UNAVAILABLE`: Discord is not running; one line in the log, then a new attempt every 2 seconds, doubled up to one
  minute, so the presence comes back by itself when the player starts Discord;
- `DISABLED`: turned off by `setEnabled(false)`, by the test kit, by `-Dmightylib.discord=off`, or because another
  engine of the same program has the presence (Discord keeps one activity per process).

A refusal of Discord (a text it does not accept, a wrong identifier) is a warning in the log, once per message. The
account of the player is never written to the log: in debug mode, the command `discord` shows the state, the activity
wanted and the one shown, the account included, and `discord set --details "Level 3" --state Boss` tries an activity.

## Limits

- **Presence only**: joining a game, watching it and invitations through Discord are not available.
- **Java 16 or later on Linux and macOS**: Discord listens there on a Unix socket, which Java has only since version
  16. On Java 11 to 15, the presence is `UNAVAILABLE` there; on Windows it works from Java 11.
- **The desktop client of Discord**: the browser version and the mobile apps have no local connection.

## See also

- [[api:DiscordActivity.Builder]], the fields and their limits.
- [Tweak values in game](tweak-values.md), for another service of the engine driven by a command.
