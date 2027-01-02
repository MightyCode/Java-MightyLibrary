package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.saves.ESaveState;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SaveResult;
import io.github.mightycode.mightylib.saves.SaveSummary;
import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.saves.SlotEntry;
import io.github.mightycode.mightylib.saves.SlotList;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoInventory;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.gui.OptionsZone;
import io.github.mightycode.mightylibdemo.scenes.saves.AchievementsZone;
import io.github.mightycode.mightylibdemo.scenes.saves.GroundZone;
import org.joml.Vector2f;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import static org.lwjgl.glfw.GLFW.*;

/**
 * What the player keeps, four zones of a fixed interface (DemoZones.screen). slots: three slots of the saves of the
 * engine (Engine.saves()), slot1 to slot3 in saves/ of the folder of the player, each a counter kept in the save as it
 * changes, an inventory (DemoInventory, an object of Java the save writes by itself) and the position of a square put in
 * it when it is written (onSaving). 1 2 3 choose the slot and play its
 * save, a new one if it is empty; + - change the counter, I adds an item, a left click moves the square, F5 writes (on a worker,
 * atomically), F9 reads again, Delete empties the slot. F8 damages the file (cut in half, as by a disk), F4 gives it
 * the format of a later version of the engine: the text shows the state found; a slot damaged without copy or too
 * recent is not played, Delete empties it first. O writes its file as the version 1 of the demo did: read again, it is
 * converted, its first F5 keeps the file as it was, R puts it back. V gives the section of the demo a later version, as
 * a save of the next version of the game. The summary of each slot, read by the workers (readList) again after each
 * operation, shows its date, its time played, its version and its counter, a value the scene puts there. F6 turns the
 * write at the exit of the game on, in a slot apart (auto); C goes on with the last save written: the one of auto is
 * played in the slot it comes from. Delete empties auto too when it comes from the slot. options: the options
 * of the subtitles of the demo (DemoOptions), kept by the engine in options/ of the same folder (OptionsZone).
 * achievements: those of the demo (DemoAchievements), kept apart from the slots (AchievementsZone): J jumps, G rolls a
 * die, U suspends them, L opens their list. ground: a small map whose tiles a click digs and fills again (GroundZone); the tiles changed are in the save of the
 * slot.
 * Check: "?saves", "?saves list", "?saves show slot1" (the tiles of the ground too), "option list demo",
 * "achievement list", "?zone"; close
 * the window with the write at the exit on, start again, C. The time played stops while the clock of the game is paused
 * ("time pause").
 */
public class SaveSlots2D extends Scene {
    static final int SLOTS = 3;
    private static final String FOLDER = "saves";
    private static final float SQUARE = 60;
    private static final List<String> ITEMS = List.of("key", "lamp", "rope");
    static final int ADD_ITEM = GLFW_KEY_I, OLD_VERSION = GLFW_KEY_O, LATER_VERSION = GLFW_KEY_V,
            RESTORE = GLFW_KEY_R, CONTINUE = GLFW_KEY_C;
    static final int JUMP = GLFW_KEY_J, ROLL = GLFW_KEY_G, SUSPEND = GLFW_KEY_U, LIST = GLFW_KEY_L;
    // The slot of the write at the exit
    static final String EXIT_SLOT = "auto";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
            .withZone(ZoneId.systemDefault());
    // The zones, in virtual pixels of the window of 1280 x 720: {left, top, width, height}
    private static final float[] SLOTS_ZONE = {20, 60, 600, 640};
    private static final float[] OPTIONS_ZONE = {660, 60, 600, 290};
    private static final float[] ACHIEVEMENTS_ZONE = {660, 395, 600, 85};
    private static final float[] GROUND_ZONE = {660, 515, 600, 185};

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
    // What refuses the save of the slot, null for nothing, and whether its file before a conversion is kept
    private String cause;
    private boolean original;
    private List<String> files = List.of();
    // The slots with their summaries, filled by the workers, and the last ones shown until then
    private SlotList list;
    private List<SlotEntry> entries = List.of();

    private RectangleRenderer square;
    private Text state;
    // What the state shows: the text is built again only when it changes
    private String shown = "";

    static String NameOf(int slot) {
        if (slot < 1 || slot > SLOTS)
            throw new IllegalArgumentException("No slot " + slot + ", 1 to " + SLOTS);
        return "slot" + slot;
    }

    // The slot of the scene a save goes on in, 0 for the one of another scene of the demo: they share the folder
    static int SlotOf(SlotEntry entry) {
        String played = entry.name().equals(EXIT_SLOT) && entry.hasSummary() ? entry.summary().slot() : entry.name();
        for (int slot = 1; slot <= SLOTS; ++slot) {
            if (NameOf(slot).equals(played))
                return slot;
        }
        return 0;
    }

    // The last written of the slots of the scene. A game alone in its folder asks SlotList.latest
    static Optional<SlotEntry> Latest(List<SlotEntry> entries) {
        return entries.stream().filter(entry -> entry.isReady() && entry.failure() == null && SlotOf(entry) != 0
                        && (entry.state() == ESaveState.VALID || entry.state() == ESaveState.BACKUP)
                        && entry.summary().date() != null)
                .max(Comparator.comparing(entry -> entry.summary().date()));
    }

    static String TimeOf(double seconds) {
        long whole = (long) seconds;
        return String.format(Locale.ROOT, "%d:%02d:%02d", whole / 3600, whole / 60 % 60, whole % 60);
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

    // The same save as the version 1 of the demo wrote it: the items in one text value
    static byte[] OfVersion1(byte[] file) {
        return withSection(file, section -> {
            JSONObject inventory = (JSONObject) section.getJSONObject("objects").remove("inventory");
            if (inventory != null) {
                JSONObject counts = inventory.getJSONObject("items");
                List<String> items = new ArrayList<>();
                for (String item : counts.keySet())
                    items.addAll(Collections.nCopies(counts.getInt(item), item));
                section.getJSONObject("values").put(DemoInventory.OLD_ITEMS, String.join(",", items));
            }
            section.put("version", 1);
        });
    }

    // The same save as the next version of the demo would write it
    static byte[] OfNextVersion(byte[] file) {
        return withSection(file, section -> section.put("version", DemoInventory.VERSION + 1));
    }

    // The section of the demo changed in a file; without it, or not JSON, the file stays as it is
    private static byte[] withSection(byte[] file, Consumer<JSONObject> change) {
        try {
            JSONObject save = new JSONObject(new String(file, StandardCharsets.UTF_8));
            change.accept(save.getJSONObject("sections").getJSONObject(DemoPlugin.NAMESPACE));
            return save.toString(2).getBytes(StandardCharsets.UTF_8);
        } catch (JSONException e) {
            return file;
        }
    }

    private OptionsZone options;
    private AchievementsZone achievements;
    private GroundZone ground;
    // The keys of the menus drive the widgets of the options, their zone gone to
    private boolean keysToOptions;
    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{GroundZone.BATCH};
    }

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu",
                demoHelp.key(GLFW_KEY_1) + " " + demoHelp.key(GLFW_KEY_2) + " " + demoHelp.key(GLFW_KEY_3)
                        + " (or the keypad) choose the slot and play its save",
                "+ and - of the keypad (or " + demoHelp.key(GLFW_KEY_EQUAL) + " and "
                        + demoHelp.key(GLFW_KEY_MINUS) + ") change the counter",
                demoHelp.key(ADD_ITEM) + " adds an item to the inventory, an object of Java kept by the save",
                "Left click in the zone of the slots moves the square",
                "Left click on a tile of the ground digs it, or fills it again: the tiles changed are in the save",
                "F5 writes the save, F9 reads it again, Delete empties the slot",
                "F8 damages its file: F9 then finds the version before the last F5",
                "F4 gives its file the format of a later version: F9 then refuses it",
                demoHelp.key(OLD_VERSION) + " writes its file as the version 1 of the demo: F9 converts it, F5 keeps "
                        + "the original, " + demoHelp.key(RESTORE) + " puts it back",
                demoHelp.key(LATER_VERSION) + " gives its section a later version: F9 refuses it and names the demo",
                "F6 turns the write at the exit of the game, in the slot " + EXIT_SLOT + ", on or off",
                demoHelp.key(CONTINUE) + " goes on with the last save written, the one of the exit in its own slot",
                demoHelp.key(JUMP) + " jumps, " + demoHelp.key(ROLL) + " rolls a die: the achievements they unlock",
                demoHelp.key(SUSPEND) + " suspends the achievements, as a cheat does, " + demoHelp.key(LIST)
                        + " opens their list",
                "The mouse changes the options, or the keys of the menus once their zone is gone to")
                .commands("option list demo", "option set demo:subtitles.color yellow", "saves", "saves list",
                        "saves show slot1", "saves restore slot1", "achievement list",
                        "achievement reset --all");

        zones = DemoZones.screen(this);
        zones.place("slots", SLOTS_ZONE[0], SLOTS_ZONE[1], SLOTS_ZONE[2], SLOTS_ZONE[3]);
        zones.place("options", OPTIONS_ZONE[0], OPTIONS_ZONE[1], OPTIONS_ZONE[2], OPTIONS_ZONE[3]);
        zones.place("achievements", ACHIEVEMENTS_ZONE[0], ACHIEVEMENTS_ZONE[1], ACHIEVEMENTS_ZONE[2],
                ACHIEVEMENTS_ZONE[3]);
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
        achievements = new AchievementsZone(this, ACHIEVEMENTS_ZONE);
        achievements.launch();
        ground = new GroundZone(this, GROUND_ZONE);
        ground.launch(resources().getResource(TileMap.class, GroundZone.MAP));
        zones.place("ground", GROUND_ZONE[0], GROUND_ZONE[1], GROUND_ZONE[2], GROUND_ZONE[3]);
        zones.status("ground", ground::state);
        zones.status("options", options::state);
        zones.status("achievements", achievements::state);
        zones.status("slots", () -> shown);

        read();
    }

    @Override
    public void update() {
        super.update();
        // The keys are for the list of the achievements
        if (!screens().isEmpty())
            return;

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
            else
                ground.click(mouse.x, mouse.y);
        }

        if (keyboard.keyPressed(GLFW_KEY_F5) && saves.hasCurrent())
            ask("write", saves.write());
        if (keyboard.keyPressed(GLFW_KEY_F8))
            changeFile("damage", SaveSlots2D::Damaged);
        if (keyboard.keyPressed(GLFW_KEY_F4))
            changeFile("later version", SaveSlots2D::TooRecent);
        if (keyboard.keyPressed(ADD_ITEM) && saves.hasCurrent())
            addItem();
        if (keyboard.keyPressed(OLD_VERSION))
            changeFile("version 1", SaveSlots2D::OfVersion1);
        if (keyboard.keyPressed(LATER_VERSION))
            changeFile("next version", SaveSlots2D::OfNextVersion);
        if (keyboard.keyPressed(RESTORE))
            restore();
        if (keyboard.keyPressed(GLFW_KEY_F6))
            saves.setWriteOnExit(!saves.isWriteOnExit()).setExitSlot(EXIT_SLOT);
        if (keyboard.keyPressed(CONTINUE))
            playLatest();
        if (keyboard.keyPressed(GLFW_KEY_F9))
            read();
        if (keyboard.keyPressed(GLFW_KEY_DELETE))
            empty();

        if (keyboard.keyPressed(JUMP))
            achievements.jump();
        if (keyboard.keyPressed(ROLL))
            achievements.roll();
        if (keyboard.keyPressed(SUSPEND))
            achievements.cheat();
        if (keyboard.keyPressed(LIST))
            achievements.openList();
        achievements.update();

        if (zones.isCurrent("options") != keysToOptions) {
            keysToOptions = !keysToOptions;
            options.giveKeys(keysToOptions);
        }
        options.update();
        // Another save when the slot was read, emptied or left: its ground is the one of this save
        ground.play(saves.hasCurrent() ? saves.current() : null);
        ground.update();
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

    // Emptied, then a new save in it. The write of the exit too, or C would bring the save deleted back
    private void empty() {
        String name = NameOf(slot);
        CompletableFuture<Void> deleted = saves.delete(name);
        for (SlotEntry entry : entries) {
            if (entry.name().equals(EXIT_SLOT) && SlotOf(entry) == slot)
                deleted = CompletableFuture.allOf(deleted, saves.delete(EXIT_SLOT));
        }
        ask("delete", deleted);
        saves.create(name);
    }

    // What the disk holds for the slot now, and the files of the folder
    private void look() throws IOException {
        found = "unreadable";
        files = playerData.list(FOLDER);
        list = saves.readList();
        see(saves.read(NameOf(slot)));
    }

    private void see(SaveResult result) {
        found = StateName(result.state());
        cause = result.problem() == null ? null
                : (result.namespace() == null ? "" : result.namespace() + ": ") + result.problem();
        original = saves.hasOriginal(NameOf(slot));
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
            list = saves.readList();
            SaveResult result = saves.load(NameOf(slot));
            see(result);
            status = found;
            if (result.state() == ESaveState.ABSENT)
                saves.create(NameOf(slot));
        } catch (IOException e) {
            status = "can't read: " + e.getMessage();
        }
        if (saves.hasCurrent())
            placeSquare();
    }

    // "Continue": the save of the exit goes on in the slot it comes from, unless another game took it since
    private void playLatest() {
        operationName = "continue";
        operation = null;
        settled = true;
        try {
            // Read now: the list shown does not know what was written elsewhere (command saves)
            List<SlotEntry> read = new ArrayList<>(List.of(saves.readSummary(EXIT_SLOT)));
            for (int i = 1; i <= SLOTS; ++i)
                read.add(saves.readSummary(NameOf(i)));
            Optional<SlotEntry> latest = Latest(read);
            if (latest.isEmpty()) {
                status = "no save";
                return;
            }
            String name = latest.get().name();
            int played = SlotOf(latest.get());
            SaveResult result = saves.load(name, NameOf(played));
            status = name + " " + StateName(result.state()) + ", played in " + NameOf(played);
            if (result.hasSave()) {
                slot = played;
                placeSquare();
            }
            look();
        } catch (IllegalStateException e) {
            status = "refused: " + e.getMessage();
        } catch (IOException e) {
            status = "can't read: " + e.getMessage();
        }
    }

    // Where the save played has it
    private void placeSquare() {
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

    // Nothing else to call: the save writes the object as it is at each write
    private void addItem() {
        DemoInventory inventory = saves.current().get(DemoInventory.SAVED);
        inventory.add(ITEMS.get(inventory.size() % ITEMS.size()));
    }

    // The file before its conversion; F9 converts it again
    private void restore() {
        try {
            if (saves.hasOriginal(NameOf(slot)))
                ask("restore", saves.restoreOriginal(NameOf(slot)));
        } catch (IOException e) {
            status = "can't read the original: " + e.getMessage();
        }
    }

    private void moveSquare(float x, float y) {
        this.x = x;
        this.y = y;
        square.setPosition(new Vector2f(x - SQUARE / 2, y - SQUARE / 2));
    }

    // Each write, the one of the exit of the game too
    @Override
    public void onSaving(GameSave save) {
        SavedValues values = save.section(DemoPlugin.NAMESPACE).values().setFloat("x", x).setFloat("y", y);
        save.summary().values(DemoPlugin.NAMESPACE).setInt("count", values.getInt("count", 0));
    }

    private static String Describe(SlotEntry entry) {
        if (!entry.isReady())
            return "being read";
        if (!entry.hasSummary())
            return entry.failure() == null ? StateName(entry.state()) : "unreadable";

        SaveSummary summary = entry.summary();
        return (summary.date() == null ? "no date" : DATE.format(summary.date())) + ", " + TimeOf(summary.playTime())
                + (summary.gameVersion() == null ? "" : ", " + summary.gameVersion())
                + ", counter " + summary.values(DemoPlugin.NAMESPACE).getInt("count", 0);
    }

    private void refreshState() {
        if (list != null && list.isDone()) {
            entries = list.entries();
            list = null;
        }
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
                .append(" (").append(found).append(')')
                .append("\nOriginal before a conversion : ").append(original ? "kept" : "none");
        if (cause != null)
            text.append("\nCause : ").append(cause.replace(": ", ":\n  "));
        if (saves.hasCurrent())
            text.append("\nCounter : ").append(values().getInt("count", 0))
                    .append("   square : ").append(Math.round(x)).append(", ").append(Math.round(y))
                    .append("\nInventory : ").append(saves.current().get(DemoInventory.SAVED))
                    .append("\nGround : ").append(ground.state())
                    .append("\nTime played : ").append(TimeOf(saves.current().summary().playTime()));
        else
            text.append("\nNo save played : F9 reads the slot, Delete empties it");
        text.append("\nWrite at the exit (F6) : ").append(saves.isWriteOnExit() ? "on, in " + EXIT_SLOT : "off")
                .append("\nLast operation : ").append(operationName).append(" -> ").append(status)
                .append("\nSlots :");
        for (SlotEntry entry : entries) {
            if (SlotOf(entry) != 0)
                text.append("\n  ").append(entry.name()).append(" : ").append(Describe(entry));
        }
        text.append("\nFolder : ").append(playerData.folder())
                .append("\nFiles of the slot :");
        for (String file : files) {
            if (file.startsWith(FOLDER + "/" + NameOf(slot) + "."))
                text.append("\n  ").append(file);
        }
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

    // Tests: the summaries of the last operation are not shown yet, and the text of the slots
    boolean isReadingSlots() {
        return list != null || !settled;
    }

    String shown() {
        return shown;
    }

    AchievementsZone achievements() {
        return achievements;
    }

    GroundZone ground() {
        return ground;
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        square.display();
        state.display();
        options.display();
        achievements.display();
        ground.display();
        zones.display();

        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        // The settings are those of the engine: the next scene finds them as they were
        saves.close();
        saves.setWriteOnExit(false).setExitSlot(null);
        square.unload();
        state.unload();
        options.unload();
        achievements.unload();
        ground.unload();
    }
}
