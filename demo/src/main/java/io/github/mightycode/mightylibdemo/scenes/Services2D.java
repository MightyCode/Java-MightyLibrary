package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.services.DiscordZone;
import io.github.mightycode.mightylibdemo.scenes.services.ServicesZone;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ADD;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_KP_SUBTRACT;

/**
 * The services of the engine, zones of one world (DemoZones), a class each in scenes/services: the services and their
 * plugins, the sound and the tick_counter service of the demo, then the presence of the player on Discord. What the
 * scene changes out of itself is set back at its unload: the overlay of tick_counter hidden, the activity on Discord
 * cleared and the presence switched back as it was. ESCAPE goes back to the menu.
 * Check: python tools/scenario.py "scene Services2D" wait-loaded "?services" "?discord" "zone discord"
 */
public class Services2D extends Scene {
    // The rectangles of the zones in the world, from left to right: {left, top, width, height}
    private static final float[] SERVICES = {40, 90, 900, 600};
    private static final float[] DISCORD = {1000, 90, 900, 320};

    private ServicesZone services;
    private DiscordZone discord;

    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    public void launch(String[] args) {
        zones = DemoZones.of(this, DemoCamera.free(this));
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu",
                        demoHelp.key(ServicesZone.OPEN_LINK) + " opens the page of the engine in the browser (services)",
                        demoHelp.key(DiscordZone.MENU) + " (or keypad) shows the menu activity, "
                                + demoHelp.key(DiscordZone.LEVEL) + " a level with its elapsed time and a party, "
                                + demoHelp.key(DiscordZone.BOSS) + " a boss with a small image (discord)",
                        // The keypad first: its signs are the same in every layout
                        demoHelp.key(GLFW_KEY_KP_ADD) + " and " + demoHelp.key(GLFW_KEY_KP_SUBTRACT)
                                + " of the keypad (or " + demoHelp.key(DiscordZone.PARTY_UP) + " and "
                                + demoHelp.key(DiscordZone.PARTY_DOWN) + ") change the size of the party (discord)",
                        demoHelp.key(DiscordZone.CLEAR) + " clears the activity (discord)",
                        demoHelp.key(DiscordZone.SWITCH)
                                + " switches the presence off and on, the option of a player (discord)")
                .commands("services",
                        "discord",
                        "discord set --details <text>",
                        "discord clear");
        setClearColor(225, 225, 232, 1f);

        services = new ServicesZone(engine(), SERVICES);
        discord = new DiscordZone(engine(), DISCORD);
        zones.place("services", SERVICES[0], SERVICES[1], SERVICES[2], SERVICES[3]);
        zones.place("discord", DISCORD[0], DISCORD[1], DISCORD[2], DISCORD[3]);

        services.launch();
        discord.launch();
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }

        KeyboardManager keyboard = context().getInputManager().getKeyboardManager();
        services.update(keyboard);
        discord.update(keyboard);
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        services.display();
        discord.display();
        zones.display();

        super.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        if (services != null) {
            services.unload();
            discord.unload();
        }
    }
}
