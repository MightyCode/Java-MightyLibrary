package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.integrations.discord.DiscordPlugin;
import io.github.mightycode.mightylib.main.*;
import io.github.mightycode.mightylib.main.monitors.MonitorSelectors;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylibdemo.scenes.Menu2D;

/**
 * Main class of the project.
 *
 * @author MightyCode
 * @version of the library : 0.1.3
 */
public class Main {

    /**
     * Run the game.
     */
    public static void main(String[] args) {
        System.exit(MainLoop.run(createConfig()));
    }

    // The Discord application of the demo (Developer Portal of Discord, public): its name is shown on the profiles,
    // its images are named by these keys (Rich Presence, Art Assets)
    public static final String DISCORD_APPLICATION_ID = "1581765744063025174";
    public static final String DISCORD_LARGE_IMAGE = "logo";
    public static final String DISCORD_SMALL_IMAGE = "boss";

    // Test of the commands of a released game: RELEASE mode (no debug server), player access USER, cheats allowed
    private static final String RELEASE_PROPERTY = "demo.release";
    // Maximum access of the build (none, user, cheat, dev): DEV in debug mode by default; none: no console at all
    private static final String MAX_COMMAND_ACCESS_PROPERTY = "demo.commands.max";

    // off: without the mod of Greenhouse2D, as a player who took it out (what it left in their saves is kept)
    private static final String HERBS_PROPERTY = "demo.herbs";

    // Frames per second of a measure (tools/surface_cost.py): a card that waits between two frames lowers its frequency
    private static final String FPS_PROPERTY = "demo.fps";
    private static final int FPS = 70;

    public static EngineConfig createConfig() {
        return createConfig(!"off".equals(System.getProperty(HERBS_PROPERTY)));
    }

    static EngineConfig createConfig(boolean herbs) {
        EngineConfig config = createBaseConfig();
        // After the plugin of the game, whose catalog it completes
        if (herbs)
            config.addPlugin(new HerbsPlugin());

        if (Boolean.getBoolean(RELEASE_PROPERTY)) {
            config.setMode(EEngineMode.RELEASE)
                    .setCommandAccess(ECommandLevel.USER)
                    .setMaxCommandAccess(ECommandLevel.CHEAT);
        }

        String max = System.getProperty(MAX_COMMAND_ACCESS_PROPERTY);
        if (max != null)
            config.setMaxCommandAccess(max.trim().equalsIgnoreCase("none") ? null : ECommandLevel.Parse(max));

        return config;
    }

    private static EngineConfig createBaseConfig() {
        return new EngineConfig()
                .setStartScene(Menu2D::new)
                .setLoadingScene(DemoLoadingScene::new)
                // Screen of the window, tools/scenario.py overrides it to open the tests on another screen
                .setMonitorSelector(MonitorSelectors.Primary())
                .setDisplay(new DisplaySettings().setResizable(true))
                .setProjectName("Java-MightyLibrary")
                .setIconName("icon16", "icon24", "icon", "icon48")
                .setFps(Integer.getInteger(FPS_PROPERTY, FPS))
                .setTps(70)
                .setGainTreePath("sounds/sounds.gaintree")
                .setMode(EEngineMode.DEBUG)
                // The player turns the cheats on with "cheats on" (always on in DEV)
                .setCheatCommand(true)
                // Set to true to locate an OpenGL error, it slows down rendering
                .setOpenGLErrorCheck(false)
                .addPlugin(new DemoPlugin())
                // The options and the actions of a sample game, in a namespace of their own
                .addPlugin(new GreenhousePlugin())
                // The presence on Discord (scene Services2D, zone discord); off under the test kit and with
                // -Dmightylib.discord=off
                .addPlugin(new DiscordPlugin(DISCORD_APPLICATION_ID))
                //.setResourcesLoadingMethod(new Resources.AllResourcesMethod())
                .setResourcesLoadingMethod(new Resources.BatchResourcesMethod("init"));
    }
}
