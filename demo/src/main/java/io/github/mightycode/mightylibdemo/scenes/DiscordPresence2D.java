package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.integrations.discord.DiscordActivity;
import io.github.mightycode.mightylib.integrations.discord.DiscordPlugin;
import io.github.mightycode.mightylib.integrations.discord.EActivityType;
import io.github.mightycode.mightylib.integrations.discord.IDiscordService;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.Main;
import org.joml.Vector2f;

import java.time.Instant;
import java.util.Locale;

import static org.lwjgl.glfw.GLFW.*;

/**
 * The presence of the player on Discord (DiscordPlugin added by Main with the application of the demo): the state of
 * the service on screen, three activities to choose. 1 menu, 2 level with the elapsed time and a party of 1 to 4,
 * 3 boss with a small image; + and - change the size of the party, C clears the activity, E switches the presence off
 * and on (the option of a player). Discord must run on this computer to see the profile change. ESCAPE: menu.
 * Check: python tools/scenario.py "scene DiscordPresence2D" wait-loaded "input key 2" "?discord"
 */
public class DiscordPresence2D extends Scene {
    private static final int PARTY_MAX = 4;

    private IDiscordService presence;
    private Text status;
    private Text help;
    private String shownStatus = "";
    private int chosen;
    private int partySize = 1;
    // The start of the level, kept while its party changes: Discord counts from it
    private Instant levelStart;

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .keys("1 menu",
                        "2 level with the elapsed time and a party of 1 to 4 (+ and - change its size)",
                        "3 boss with a small image",
                        "C clears the activity",
                        "E switches the presence off and on (the option of a player)")
                .commands("discord");

        DemoCamera.free(this);
        setClearColor(0.18f, 0.2f, 0.32f);

        presence = DiscordPlugin.service(engine());
        status = text(new Vector2f(30, 30), 24);
        help = text(new Vector2f(30, 330), 22).setText("1: menu   2: level (elapsed time, party)   3: boss (small image)"
                + "\n+ / -: size of the party   C: clear   E: presence on / off"
                + "\nApplication of the demo: " + Main.DISCORD_APPLICATION_ID
                + "\nCommand: discord (state, set, clear, enable, disable)   ESCAPE: menu");
        showStatus();
    }

    private Text text(Vector2f position, float size) {
        Text text = new Text();
        text.setReferenceCamera(screenCamera2D());
        text.setFontSize(size)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setPosition(position)
                .setColor(new Color4f(1f))
                .setText(" ");
        return text;
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            sceneManager().setNewScene(new MenuScene(), new String[]{});
            return;
        }

        if (presence != null) {
            KeyboardManager keyboard = context().getKeyboardManager();
            if (keyboard.keyPressed(GLFW_KEY_1) || keyboard.keyPressed(GLFW_KEY_KP_1))
                choose(1);
            if (keyboard.keyPressed(GLFW_KEY_2) || keyboard.keyPressed(GLFW_KEY_KP_2))
                choose(2);
            if (keyboard.keyPressed(GLFW_KEY_3) || keyboard.keyPressed(GLFW_KEY_KP_3))
                choose(3);
            if (keyboard.keyPressed(GLFW_KEY_KP_ADD) || keyboard.keyPressed(GLFW_KEY_EQUAL))
                changeParty(1);
            if (keyboard.keyPressed(GLFW_KEY_KP_SUBTRACT) || keyboard.keyPressed(GLFW_KEY_MINUS))
                changeParty(-1);
            if (keyboard.keyPressed(GLFW_KEY_C)) {
                chosen = 0;
                presence.clearActivity();
            }
            if (keyboard.keyPressed(GLFW_KEY_E))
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
                    + (presence.isEnabled() ? "" : " (switched off: E)")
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

    @Override
    public void display() {
        setVirtualScene();
        clear();

        status.display();
        help.display();

        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        status.unload();
        help.unload();
    }
}
