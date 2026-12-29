package io.github.mightycode.mightylib.integrations.discord;

import io.github.mightycode.mightylib.integrations.discord.internal.DiscordClient;
import io.github.mightycode.mightylib.integrations.discord.internal.IDiscordTransport;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Adds the presence on Discord to the engine: {@code config.addPlugin(new DiscordPlugin("123456789012345678"))} with
 * the identifier of the application of the game, made on the Developer Portal of Discord (public, it is no secret).
 * Registers the service {@link DiscordServices#PRESENCE} (read by {@link #service}), the command {@code discord} and
 * the category {@link #LOG_CATEGORY} of the log. Without this plugin, nothing of Discord runs.
 * The presence is off under the test kit, with the property {@code -Dmightylib.discord=off}, and for every engine of
 * the process but the first that has it.
 */
public final class DiscordPlugin implements IPlugin {
    /** The namespace of the plugin: its service and its command. */
    public static final String NAMESPACE = "mightylib_discord";
    /** The category of its messages in the log. */
    public static final String LOG_CATEGORY = "discord";
    /** {@code off} (or {@code false}) switches the presence off, for every engine of the process. */
    public static final String PROPERTY = "mightylib.discord";

    private final String applicationId;
    private DiscordActivity startActivity;
    private long minIntervalMillis = DiscordClient.DEFAULT_MIN_INTERVAL_MILLIS;
    // Tests: a fake Discord instead of the real one, even under the test kit
    private IDiscordTransport transport;
    private Supplier<List<String>> paths;

    /**
     * @param applicationId the identifier of the application on the Developer Portal of Discord (its digits)
     * @throws IllegalArgumentException when it is not made of digits
     */
    public DiscordPlugin(String applicationId) {
        Objects.requireNonNull(applicationId, "applicationId");
        if (applicationId.isEmpty() || !applicationId.chars().allMatch(c -> c >= '0' && c <= '9'))
            throw new IllegalArgumentException("The identifier of a Discord application is made of digits, got ->"
                    + applicationId + "<-");
        this.applicationId = applicationId;
    }

    /**
     * The presence of the service attached to the engine, null without this plugin (the game runs the same without
     * it). Any thread.
     */
    public static IDiscordService service(Engine engine) {
        return engine.hasService(DiscordServices.PRESENCE) ? engine.service(DiscordServices.PRESENCE) : null;
    }

    /**
     * The activity shown from the first tick when no scene has set one; null for none. A player whose option switched
     * the presence off at the start never shows it. Before addPlugin.
     */
    public DiscordPlugin withStartActivity(DiscordActivity activity) {
        this.startActivity = activity;
        return this;
    }

    /**
     * The least time between two activities sent (4 seconds by default: Discord takes about five updates per 20
     * seconds); the changes in between are merged into the last one. Before addPlugin.
     * @throws IllegalArgumentException when negative
     */
    public DiscordPlugin withMinInterval(Duration interval) {
        if (interval.isNegative())
            throw new IllegalArgumentException("Negative interval " + interval);
        this.minIntervalMillis = interval.toMillis();
        return this;
    }

    public String applicationId() {
        return applicationId;
    }

    // Tests of the library: this transport and these paths, even under the test kit
    DiscordPlugin withTransport(IDiscordTransport transport, Supplier<List<String>> paths) {
        this.transport = Objects.requireNonNull(transport, "transport");
        this.paths = Objects.requireNonNull(paths, "paths");
        return this;
    }

    @Override
    public String namespace() {
        return NAMESPACE;
    }

    @Override
    public void register(EngineRegistry registry) {
        registry.services().register(DiscordServices.PRESENCE,
                        engine -> DiscordPresenceService.create(engine, applicationId, startActivity, minIntervalMillis,
                                transport, paths))
                .fallback(engine -> DiscordPresenceService.inert(applicationId, startActivity));
        registry.commands().register(new DiscordGenCom());
    }
}
