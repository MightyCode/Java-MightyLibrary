package io.github.mightycode.mightylibdemo.scenes.services;

import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.integrations.discord.DiscordActivity;
import io.github.mightycode.mightylib.integrations.discord.DiscordPlugin;
import io.github.mightycode.mightylib.integrations.discord.EActivityType;
import io.github.mightycode.mightylib.integrations.discord.IDiscordService;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import io.github.mightycode.mightylibdemo.main.Main;

import java.time.Instant;
import java.util.Locale;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_1;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_2;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_3;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_C;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_E;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_EQUAL;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_KP_1;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_KP_2;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_KP_3;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ADD;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_KP_SUBTRACT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_MINUS;

/**
 * The presence of the player on Discord (DiscordPlugin added by Main with the application of the demo): the state of
 * the service and three activities to choose, a menu, a level with the elapsed time and a party of 1 to 4, a boss
 * with a small image. Discord must run on this computer to see the profile change; off under the test kit. The
 * activity is cleared and the presence switched back as it was when the zone is unloaded.
 */
public final class DiscordZone {
    /** The keys of the zone (GLFW_KEY_..., positions), for the help of the scene. */
    public static final int MENU = GLFW_KEY_1;
    public static final int LEVEL = GLFW_KEY_2;
    public static final int BOSS = GLFW_KEY_3;
    public static final int PARTY_UP = GLFW_KEY_EQUAL;
    public static final int PARTY_DOWN = GLFW_KEY_MINUS;
    public static final int CLEAR = GLFW_KEY_C;
    public static final int SWITCH = GLFW_KEY_E;

    private static final int PARTY_MAX = 4;

    private final Engine engine;
    private final DemoZoneArea area;

    private IDiscordService presence;
    // The presence switched on or off when the zone was launched: set back at its unload
    private boolean wasEnabled;
    private Text status;
    private String shownStatus = "";
    private int chosen;
    private int partySize = 1;
    // The start of the level, kept while its party changes: Discord counts from it
    private Instant levelStart;

    // rect = {left, top, width, height} in units of the world
    public DiscordZone(Engine engine, float[] rect) {
        this.engine = engine;
        area = new DemoZoneArea(rect);
    }

    public void launch() {
        area.launch();
        presence = DiscordPlugin.service(engine);
        if (presence != null)
            wasEnabled = presence.isEnabled();

        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Presence on Discord");
        area.text(DemoZoneArea.MARGIN, 60, 18).setText("Application of the demo: " + Main.DISCORD_APPLICATION_ID);
        status = area.text(DemoZoneArea.MARGIN, 100, 22);
        showStatus();
    }

    public void update(KeyboardManager keyboard) {
        if (presence != null) {
            if (keyboard.keyPressed(MENU) || keyboard.keyPressed(GLFW_KEY_KP_1))
                choose(1);
            if (keyboard.keyPressed(LEVEL) || keyboard.keyPressed(GLFW_KEY_KP_2))
                choose(2);
            if (keyboard.keyPressed(BOSS) || keyboard.keyPressed(GLFW_KEY_KP_3))
                choose(3);
            if (keyboard.keyPressed(PARTY_UP) || keyboard.keyPressed(GLFW_KEY_KP_ADD))
                changeParty(1);
            if (keyboard.keyPressed(PARTY_DOWN) || keyboard.keyPressed(GLFW_KEY_KP_SUBTRACT))
                changeParty(-1);
            if (keyboard.keyPressed(CLEAR)) {
                chosen = 0;
                presence.clearActivity();
            }
            if (keyboard.keyPressed(SWITCH))
                presence.setEnabled(!presence.isEnabled());
        }

        showStatus();
    }

    private void choose(int activity) {
        if (activity == 2 && chosen != 2)
            levelStart = Instant.now();
        chosen = activity;
        presence.setActivity(activity(activity));
    }

    private void changeParty(int change) {
        partySize = Math.max(1, Math.min(PARTY_MAX, partySize + change));
        if (chosen == 2)
            presence.setActivity(activity(2));
    }

    private DiscordActivity activity(int activity) {
        switch (activity) {
            case 1:
                return DiscordActivity.builder().details("In the menu").state("Choosing a scene")
                        .largeImage(Main.DISCORD_LARGE_IMAGE, "MightyLibrary demo").build();
            case 2:
                return DiscordActivity.builder().details("Level 1 - The forest").state("In a party")
                        .startedAt(levelStart).party("demo-party", partySize, PARTY_MAX)
                        .largeImage(Main.DISCORD_LARGE_IMAGE, "MightyLibrary demo").build();
            default:
                return DiscordActivity.builder().type(EActivityType.COMPETING).details("Boss of the forest")
                        .state("Phase 2").startNow()
                        .largeImage(Main.DISCORD_LARGE_IMAGE, "MightyLibrary demo")
                        .smallImage(Main.DISCORD_SMALL_IMAGE, "Boss").build();
        }
    }

    // Built again only when it changes (the state changes on the thread of the client)
    private void showStatus() {
        String text;
        if (presence == null) {
            text = "No Discord plugin: Main adds it with the identifier of the application";
        } else {
            DiscordActivity activity = presence.activity();
            text = "Discord: " + presence.state().name().toLowerCase(Locale.ROOT)
                    + (presence.isEnabled() ? "" : " (switched off)")
                    + "\nActivity wanted: " + (activity == null ? "none" : describe(activity));
        }
        if (!text.equals(shownStatus)) {
            shownStatus = text;
            status.setText(text);
        }
    }

    private static String describe(DiscordActivity activity) {
        StringBuilder text = new StringBuilder();
        text.append(activity.details());
        if (activity.state() != null)
            text.append(" / ").append(activity.state());
        if (activity.partyId() != null)
            text.append(" (").append(activity.partySize()).append(" of ").append(activity.partyMax()).append(")");
        if (activity.smallImage() != null)
            text.append(", small image ").append(activity.smallImage());
        return text.toString();
    }

    public void display() {
        area.display();
    }

    // The activity cleared and the presence switched back as it was at the launch
    public void unload() {
        area.unload();
        if (presence != null) {
            presence.clearActivity();
            presence.setEnabled(wasEnabled);
            presence = null;
        }
    }
}
