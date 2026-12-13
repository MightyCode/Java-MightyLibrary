/**
 * Rich presence on Discord: what the player is doing, shown on their Discord profile (details, state, elapsed time,
 * images, party, buttons). The game adds a
 * {@link io.github.mightycode.mightylib.integrations.discord.DiscordPlugin} with the identifier of its Discord
 * application, then sets a
 * {@link io.github.mightycode.mightylib.integrations.discord.DiscordActivity} from any thread; the engine talks to the
 * Discord client running on the same computer, in the background, and never fails when it is absent.
 */
@API(status = EXPERIMENTAL)
package io.github.mightycode.mightylib.integrations.discord;

import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;
