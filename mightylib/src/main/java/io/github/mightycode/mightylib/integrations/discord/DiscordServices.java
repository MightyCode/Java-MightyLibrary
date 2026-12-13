package io.github.mightycode.mightylib.integrations.discord;

import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.services.ServiceKey;

/** The keys of the services registered by {@link DiscordPlugin}. */
public final class DiscordServices {
    private DiscordServices() {}

    /** The presence on Discord ({@code mightylib_discord:presence}); a plugin replaces it with services().replace. */
    public static final ServiceKey<IDiscordService> PRESENCE =
            ServiceKey.of(Identifier.of(DiscordPlugin.NAMESPACE, "presence"), IDiscordService.class);
}
