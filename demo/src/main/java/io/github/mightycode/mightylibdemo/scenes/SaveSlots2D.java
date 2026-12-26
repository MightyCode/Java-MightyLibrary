package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.gui.OptionsZone;
import org.joml.Vector2f;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.lwjgl.glfw.GLFW.*;

/**
 * The data of the player (Engine.playerData()), two zones of a fixed interface (DemoZones.screen). slots: three save
 * slots, saves/slot1.json to slot3.json of its folder (data/ of the working folder), each a counter and the position of
 * a square. 1 2 3 choose the slot, + - change the counter, a left click moves the square, F5 saves (on a worker,
 * atomically), F9 reads again, Delete deletes the file. The text shows what the file holds (or "empty") and the state of
 * the last operation. options: the options of the subtitles of the demo (DemoOptions), kept by the engine in options/ of
 * the same folder (OptionsZone).
 * Check: "?playerdata", "option list demo", "?zone", and data/ on the disk after quitting the game.
 */
public class SaveSlots2D extends Scene {
    static final int SLOTS = 3;
    private static final float SQUARE = 60;
    // The zones, in virtual pixels of the window of 1280 x 720: {left, top, width, height}
    private static final float[] SLOTS_ZONE = {20, 60, 600, 640};
    private static final float[] OPTIONS_ZONE = {660, 60, 600, 640};

    private PlayerData playerData;
    private int slot = 1;
    private Slot current = new Slot(0, 400, 300);

    // The last operation asked and what it is
    private CompletableFuture<Void> operation;
    private String operationName = "none";
    private String status = "";
    // The end of the last operation is shown: the file is looked at again only then, never at each frame
    private boolean settled = true;
    // No file for the slot (or a delete waiting)
    private boolean empty;

    private RectangleRenderer square;
    private Text state;
    // What the state shows: the text is built again only when it changes
    private String shown = "";

    // What a slot holds; its file is JSON: {"count": 3, "x": 400.0, "y": 300.0}
    static final class Slot {
        final int count;
        final float x;
        final float y;

        Slot(int count, float x, float y) {
            this.count = count;
            this.x = x;
            this.y = y;
        }

        String toJson() {
            return new JSONObject().put("count", count).put("x", x).put("y", y).toString(2);
        }

        /**
         * @throws IllegalArgumentException if the text is not a slot (not JSON, a value missing or of another type)
         */
        static Slot Parse(String json) {
            try {
                JSONObject object = new JSONObject(json);
                return new Slot(object.getInt("count"), object.getFloat("x"), object.getFloat("y"));
            } catch (JSONException e) {
                throw new IllegalArgumentException("Not a save slot: " + e.getMessage(), e);
            }
        }

        static String PathOf(int slot) {
            if (slot < 1 || slot > SLOTS)
                throw new IllegalArgumentException("No slot " + slot + ", 1 to " + SLOTS);
            return "saves/slot" + slot + ".json";
        }
    }

    private OptionsZone options;
    // The keys of the menus drive the widgets of the options, their zone gone to
    private boolean keysToOptions;
    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu",
                demoHelp.key(GLFW_KEY_1) + " " + demoHelp.key(GLFW_KEY_2) + " " + demoHelp.key(GLFW_KEY_3)
                        + " (or the keypad) choose the slot and read it",
                "+ and - of the keypad (or " + demoHelp.key(GLFW_KEY_EQUAL) + " and "
                        + demoHelp.key(GLFW_KEY_MINUS) + ") change the counter",
                "Left click in the zone of the slots moves the square",
                "F5 writes the slot, F9 reads it again, Delete deletes it",
                "The mouse changes the options, or the keys of the menus once their zone is gone to")
                .commands("option list demo", "option set demo:subtitles.color yellow", "playerdata");

        zones = DemoZones.screen(this);
        zones.place("slots", SLOTS_ZONE[0], SLOTS_ZONE[1], SLOTS_ZONE[2], SLOTS_ZONE[3]);
        zones.place("options", OPTIONS_ZONE[0], OPTIONS_ZONE[1], OPTIONS_ZONE[2], OPTIONS_ZONE[3]);
        setClearColor(0.15f, 0.17f, 0.2f);
        playerData = engine().playerData();

        square = new RectangleRenderer("colorShape2D");
        square.setColorMode(new Color4f(0.9f, 0.6f, 0.2f, 1f));
        square.setSizePix(SQUARE, SQUARE);
        square.setReferenceCamera(screenCamera2D());

        state = new Text();
        state.setFontSize(20).setReference(EDirection.LeftUp).setColor(new Color4f(0.85f, 0.9f, 1f, 1))
                .setPosition(new Vector2f(SLOTS_ZONE[0] + 10, SLOTS_ZONE[1] + 10));
        state.setReferenceCamera(screenCamera2D());

        options = new OptionsZone(this, OPTIONS_ZONE);
        options.launch();
        zones.status("options", options::state);

        setCurrent(current);
        read();
    }

    @Override
    public void update() {
        super.update();

        KeyboardManager keyboard = context().getKeyboardManager();
        if (keyboard.keyPressed(GLFW_KEY_ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }

        for (int i = 1; i <= SLOTS; ++i) {
            if (keyboard.keyPressed(GLFW_KEY_0 + i) || keyboard.keyPressed(GLFW_KEY_KP_0 + i)) {
                slot = i;
                read();
            }
        }
        if (keyboard.keyPressed(GLFW_KEY_KP_ADD) || keyboard.keyPressed(GLFW_KEY_EQUAL))
            setCurrent(new Slot(current.count + 1, current.x, current.y));
        if (keyboard.keyPressed(GLFW_KEY_KP_SUBTRACT) || keyboard.keyPressed(GLFW_KEY_MINUS))
            setCurrent(new Slot(current.count - 1, current.x, current.y));
        if (context().getInputManager().inputPressed(ActionId.LEFT_CLICK)) {
            Vector2f mouse = screenCamera2D().transformPosition(context().getMouseManager().pos());
            if (InSlots(mouse))
                setCurrent(new Slot(current.count, mouse.x, mouse.y));
        }

        if (keyboard.keyPressed(GLFW_KEY_F5))
            ask("save", playerData.write(Slot.PathOf(slot), current.toJson()));
        if (keyboard.keyPressed(GLFW_KEY_F9))
            read();
        if (keyboard.keyPressed(GLFW_KEY_DELETE))
            ask("delete", playerData.delete(Slot.PathOf(slot)));

        if (zones.isCurrent("options") != keysToOptions) {
            keysToOptions = !keysToOptions;
            options.giveKeys(keysToOptions);
        }
        options.update();
        refreshState();
    }

    private static boolean InSlots(Vector2f point) {
        return point.x >= SLOTS_ZONE[0] && point.x <= SLOTS_ZONE[0] + SLOTS_ZONE[2]
                && point.y >= SLOTS_ZONE[1] && point.y <= SLOTS_ZONE[1] + SLOTS_ZONE[3];
    }

    private void ask(String name, CompletableFuture<Void> future) {
        operationName = name;
        operation = future;
        settled = false;
        // The operation waiting is seen at once, without reading the disk
        empty = !playerData.exists(Slot.PathOf(slot));
    }

    // Reads the slot: an operation waiting is seen (its content, or empty for a delete)
    private void read() {
        operation = null;
        settled = true;
        operationName = "read";
        empty = false;
        try {
            Optional<String> content = playerData.readString(Slot.PathOf(slot));
            if (content.isPresent()) {
                setCurrent(Slot.Parse(content.get()));
                status = "read";
            } else {
                setCurrent(new Slot(0, current.x, current.y));
                status = "empty slot";
                empty = true;
            }
        } catch (IOException e) {
            status = "can't read: " + e.getMessage();
        } catch (IllegalArgumentException e) {
            status = "invalid file: " + e.getMessage();
        }
    }

    // The square follows the slot only when it changes
    private void setCurrent(Slot slot) {
        current = slot;
        square.setPosition(new Vector2f(slot.x - SQUARE / 2, slot.y - SQUARE / 2));
    }

    private void refreshState() {
        if (operation != null && !settled) {
            if (!operation.isDone()) {
                status = "waiting";
            } else {
                settled = true;
                // Written, deleted or failed: what the disk holds now
                empty = !playerData.exists(Slot.PathOf(slot));
                status = Outcome(operation, operationName);
            }
        }

        String path = Slot.PathOf(slot);
        StringBuilder text = new StringBuilder();
        text.append("Slot ").append(slot).append(" : ").append(path)
                .append(empty ? " (empty)" : "")
                .append("\nCounter : ").append(current.count)
                .append("   square : ").append(Math.round(current.x)).append(", ").append(Math.round(current.y))
                .append("\nLast operation : ").append(operationName).append(" -> ").append(status)
                .append("\nFolder : ").append(playerData.folder());
        if (!shown.contentEquals(text)) {
            shown = text.toString();
            state.setText(shown);
        }
    }

    // The state of a finished operation
    private static String Outcome(CompletableFuture<Void> operation, String operationName) {
        if (!operation.isCompletedExceptionally())
            return "delete".equals(operationName) ? "deleted" : "written";

        try {
            operation.join();
            return "failed";
        } catch (CompletionException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            return "failed: " + cause.getMessage();
        }
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        square.display();
        state.display();
        options.display();
        zones.display();

        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        square.unload();
        state.unload();
        options.unload();
    }
}
