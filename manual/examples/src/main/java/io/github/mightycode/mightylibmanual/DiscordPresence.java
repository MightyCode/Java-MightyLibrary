package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.integrations.discord.DiscordActivity;
import io.github.mightycode.mightylib.integrations.discord.DiscordPlugin;
import io.github.mightycode.mightylib.integrations.discord.IDiscordService;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.scenes.Scene;

/**
 * The presence on Discord (guide "Show the game on Discord"): the plugin added to the configuration, the activity of
 * a level set when it starts.
 */
public final class DiscordPresence {
    private DiscordPresence() {}

    // @start region=config
    public static EngineConfig config() {
        return new EngineConfig()
                .setStartScene(ForestLevel::new)
                // The Application ID of your application, on the Developer Portal of Discord
                .addPlugin(new DiscordPlugin("123456789012345678"));
    }
    // @end

    // @start region=scene
    public static class ForestLevel extends Scene {
        @Override
        public void launch(String[] args) {
            // Null when the game runs without the plugin
            IDiscordService presence = DiscordPlugin.service(engine());
            if (presence != null) {
                presence.setActivity(DiscordActivity.builder()
                        .details("Level 1 - The forest")
                        .state("Looking for the stone")
                        // The time elapsed in the level, counted by Discord
                        .startNow()
                        // An image uploaded to the application, by its key
                        .largeImage("forest", "The forest")
                        .build());
            }
        }
    }
    // @end
}
