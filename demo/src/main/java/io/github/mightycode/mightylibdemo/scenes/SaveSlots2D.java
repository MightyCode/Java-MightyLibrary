package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.saves.ESaveState;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.gui.OptionsZone;
import org.joml.Vector2f;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.UnaryOperator;

import static org.lwjgl.glfw.GLFW.*;

/**
 * What the player keeps, two zones of a fixed interface (DemoZones.screen). slots: three slots of the saves of the
 * engine (Engine.saves()), slot1 to slot3 in saves/ of the folder of the player, each a counter kept in the save as it
 * changes and the position of a square put in it when it is written (onSaving). 1 2 3 choose the slot and play its
 * save, a new one if it is empty; + - change the counter, a left click moves the square, F5 writes (on a worker,
 * atomically), F9 reads again, Delete empties the slot. F8 damages the file (cut in half, as by a disk), F4 gives it
 * the format of a later version of the engine: the text shows the state found; a slot damaged without copy or too
 * recent is not played, Delete empties it first. F6 turns the write at the exit of the game on. options: the options
 * of the subtitles of the demo (DemoOptions), kept by the engine in options/ of the same folder (OptionsZone).
 * Check: "?saves", "?saves list", "?saves show slot1", "option list demo", "?zone"; close the window with the write at
 * the exit on, then start again.
 */
public class SaveSlots2D extends Scene {
    static final int SLOTS = 3;
    private static final String FOLDER = "saves";
    private static final float SQUARE = 60;
    // The zones, in virtual pixels of the window of 1280 x 720: {left, top, width, height}
    private static final float[] SLOTS_ZONE = {20, 60, 600, 640};
    private static final float[] OPTIONS_ZONE = {660, 60, 600, 640};

    private PlayerData playerData;
    private GameSaves saves;
    private int slot = 1;
    // The position of the square lives here, it goes in the save when it is written (onSaving)
    private float x = 400, y = 300;

    // The last operation asked and what it is
    private CompletableFuture<Void> operation;
    private String operationName = "none";
    private String status = "";
    // The end of the last operation is shown: the file is looked at again only then, never at each frame
    private boolean settled = true;
    // What the disk held at the last look: the state of the slot and the files of its folder
    private String found = "";
    private List<String> files = List.of();

    private RectangleRenderer square;
    private Text state;
    // What the state shows: the text is built again only when it changes
    private String shown = "";

    static String NameOf(int slot) {
        if (slot < 1 || slot > SLOTS)
            throw new IllegalArgumentException("No slot " + slot + ", 1 to " + SLOTS);
        return "slot" + slot;
    }

    private static String PathOf(int slot) {
        return FOLDER + "/" + NameOf(slot) + ".json";
    }

    // The first half of a file: what a stopped copy or a failing disk leaves
    static byte[] Damaged(byte[] file) {
        return Arrays.copyOf(file, file.length / 2);
    }

    // The same save as a later version of the engine would write it; a file that is not JSON stays as it is
    static byte[] TooRecent(byte[] file) {
        try {
            JSONObject save = new JSONObject(new String(file, StandardCharsets.UTF_8));
            return save.put("format", save.optInt("format") + 1).toString(2).getBytes(StandardCharsets.UTF_8);
        } catch (JSONException e) {
            return file;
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
                        + " (or the keypad) choose the slot and play its save",
                "+ and - of the keypad (or " + demoHelp.key(GLFW_KEY_EQUAL) + " and "
                        + demoHelp.key(GLFW_KEY_MINUS) + ") change the counter",
                "Left click in the zone of the slots moves the square",
                "F5 writes the save, F9 reads it again, Delete empties the slot",
                "F8 damages its file: F9 then finds the version before the last F5",
                "F4 gives its file the format of a later version: F9 then refuses it",
                "F6 turns the write at the exit of the game on or off",
                "The mouse changes the options, or the keys of the menus once their zone is gone to")
                .commands("option list demo", "option set demo:subtitles.color yellow", "saves", "saves list",
                        "saves show slot1");

        zones = DemoZones.screen(this);
        zones.place("slots", SLOTS_ZONE[0], SLOTS_ZONE[1], SLOTS_ZONE[2], SLOTS_ZONE[3]);
        zones.place("options", OPTIONS_ZONE[0], OPTIONS_ZONE[1], OPTIONS_ZONE[2], OPTIONS_ZONE[3]);
        setClearColor(0.15f, 0.17f, 0.2f);
        playerData = engine().playerData();
        saves = engine().saves();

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
        zones.status("slots", () -> shown);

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
            addToCounter(1);
        if (keyboard.keyPressed(GLFW_KEY_KP_SUBTRACT) || keyboard.keyPressed(GLFW_KEY_MINUS))
            addToCounter(-1);
        if (context().getInputManager().inputPressed(ActionId.LEFT_CLICK)) {
            Vector2f mouse = screenCamera2D().transformPosition(context().getMouseManager().pos());
            if (InSlots(mouse))
                moveSquare(mouse.x, mouse.y);
        }

        if (keyboard.keyPressed(GLFW_KEY_F5) && saves.hasCurrent())
            ask("write", saves.write());
        if (keyboard.keyPressed(GLFW_KEY_F8))
            changeFile("damage", SaveSlots2D::Damaged);
        if (keyboard.keyPressed(GLFW_KEY_F4))
            changeFile("later version", SaveSlots2D::TooRecent);
        if (keyboard.keyPressed(GLFW_KEY_F6))
            saves.setWriteOnExit(!saves.isWriteOnExit());
        if (keyboard.keyPressed(GLFW_KEY_F9))
            read();
        if (keyboard.keyPressed(GLFW_KEY_DELETE))
            empty();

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
    }

    // As another program would: PlayerData writes the file alone, its copy stays
    private void changeFile(String name, UnaryOperator<byte[]> change) {
        String path = PathOf(slot);
        try {
            Optional<byte[]> content = playerData.read(path);
            if (content.isPresent())
                ask(name, playerData.write(path, change.apply(content.get())));
        } catch (IOException e) {
            status = "can't read: " + e.getMessage();
        }
    }

    // Emptied, then a new save in it
    private void empty() {
        String name = NameOf(slot);
        ask("delete", saves.delete(name));
        saves.create(name);
    }

    // What the disk holds for the slot now, and the files of the folder
    private void look() throws IOException {
        found = "unreadable";
        files = playerData.list(FOLDER);
        found = StateName(saves.read(NameOf(slot)).state());
    }

    private static String StateName(ESaveState state) {
        return state.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    // Plays the save of the slot: an operation waiting is seen (its content, or an empty slot for a delete)
    private void read() {
        operation = null;
        settled = true;
        operationName = "read";
        // Else a slot that is refused would leave the save of another one played
        saves.close();
        try {
            found = "unreadable";
            files = playerData.list(FOLDER);
            ESaveState state = saves.load(NameOf(slot)).state();
            found = StateName(state);
            status = found;
            if (state == ESaveState.ABSENT)
                saves.create(NameOf(slot));
        } catch (IOException e) {
            status = "can't read: " + e.getMessage();
        }
        if (saves.hasCurrent())
            moveSquare(values().getFloat("x", x), values().getFloat("y", y));
    }

    // What the demo keeps in the save played
    private SavedValues values() {
        return saves.current().section(DemoPlugin.NAMESPACE).values();
    }

    private void addToCounter(int added) {
        if (saves.hasCurrent())
            values().setInt("count", values().getInt("count", 0) + added);
    }

    private void moveSquare(float x, float y) {
        this.x = x;
        this.y = y;
        square.setPosition(new Vector2f(x - SQUARE / 2, y - SQUARE / 2));
    }

    // Each write, the one of the exit of the game too
    @Override
    public void onSaving(GameSave save) {
        save.section(DemoPlugin.NAMESPACE).values().setFloat("x", x).setFloat("y", y);
    }

    private void refreshState() {
        if (operation != null && !settled) {
            if (!operation.isDone()) {
                status = "waiting";
            } else {
                settled = true;
                status = Outcome(operation, operationName);
                try {
                    look();
                } catch (IOException e) {
                    status += ", can't read: " + e.getMessage();
                }
            }
        }

        StringBuilder text = new StringBuilder();
        text.append("Slot ").append(slot).append(" : ").append(PathOf(slot))
                .append(" (").append(found).append(')');
        if (saves.hasCurrent())
            text.append("\nCounter : ").append(values().getInt("count", 0))
                    .append("   square : ").append(Math.round(x)).append(", ").append(Math.round(y));
        else
            text.append("\nNo save played : Delete empties the slot first");
        text.append("\nWrite at the exit (F6) : ").append(saves.isWriteOnExit() ? "on" : "off")
                .append("\nLast operation : ").append(operationName).append(" -> ").append(status)
                .append("\nFolder : ").append(playerData.folder())
                .append("\nFiles of ").append(FOLDER).append(" :");
        for (String file : files)
            text.append("\n  ").append(file);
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

        // The settings are those of the engine: the next scene finds them as they were
        saves.close();
        saves.setWriteOnExit(false);
        square.unload();
        state.unload();
        options.unload();
    }
}
