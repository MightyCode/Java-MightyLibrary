package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.EEngineMode;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The model of the window of the tweaks: hierarchy and inspector rows, node chosen kept by its path, folds, search,
// scroll, state as JSON in the player folder (debug only)
@ExtendWith(BareEngineExtension.class)
class TweakInspectorModelTest {
    @TempDir
    Path folder;

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        Engine.current().log().addListener(listener);
    }

    @AfterEach
    void tearDown() {
        Engine.current().log().removeListener(listener);
    }

    private static List<String> nodePaths(TweakInspectorModel model) {
        return model.nodeRows().stream().map(row -> row.node.path()).collect(Collectors.toList());
    }

    // "#path" for a section header, the identifier for an entry
    private static List<String> entryRows(TweakInspectorModel model) {
        return model.entryRows().stream().map(row -> row.isSection() ? "#" + row.section.path() : row.entry.id())
                .collect(Collectors.toList());
    }

    private static List<String> objects(TweakInspectorModel model) {
        List<String> paths = nodePaths(model);
        return paths.subList(paths.indexOf(TweakTree.OBJECTS), paths.size());
    }

    @Test
    void hierarchyUnfoldedOnDemand() {
        TweakGroup world = Tweaks.group("world");
        world.floatValue("gravity", 1f);
        world.boolValue("debug.draw", false);
        Tweaks.group("entities.player").intValue("lives", 3);
        TweakInspectorModel model = new TweakInspectorModel(Engine.current());

        assertEquals(List.of(TweakTree.OBJECTS, "world", "entities"), objects(model), "sections unfolded");
        assertFalse(model.nodeRows().get(nodePaths(model).indexOf("world")).unfolded);
        assertTrue(model.nodeRows().get(nodePaths(model).indexOf("world")).hasChildren());

        model.toggleNode("world");
        assertEquals(List.of(TweakTree.OBJECTS, "world", "world.debug", "entities"), objects(model));
        TweakInspectorModel.NodeRow debug = model.nodeRows().get(nodePaths(model).indexOf("world.debug"));
        assertEquals(2, debug.depth);
        assertFalse(debug.hasChildren());
        model.toggleNode("world");
        assertEquals(List.of(TweakTree.OBJECTS, "world", "entities"), objects(model));
    }

    @Test
    void inspectorShowsTheEntriesThenASectionByNode() {
        TweakGroup world = Tweaks.group("world");
        world.floatValue("gravity", 1f);
        world.watchInt("bodies", () -> 2);
        world.boolValue("debug.draw", false);
        world.boolValue("debug.shapes.fill", true);
        world.button("respawn", () -> { });
        TweakInspectorModel model = new TweakInspectorModel(Engine.current());
        model.choose("world");
        assertSame(model.tree().find("world"), model.shown());
        assertEquals(List.of("world.gravity", "world.bodies", "world.respawn", "#world.debug", "world.debug.draw",
                "#world.debug.shapes", "world.debug.shapes.fill"), entryRows(model));
        assertEquals(2, model.entryRows().get(5).depth);

        model.toggleSection("world.debug.shapes");
        assertEquals(List.of("world.gravity", "world.bodies", "world.respawn", "#world.debug", "world.debug.draw",
                "#world.debug.shapes"), entryRows(model));
        assertTrue(model.entryRows().get(5).folded);
        model.toggleSection("world.debug");
        assertEquals(List.of("world.gravity", "world.bodies", "world.respawn", "#world.debug"), entryRows(model),
                "a folded section hides its sections");
        assertTrue(model.isFolded("world.debug.shapes"), "kept when its parent is folded");
    }

    @Test
    void choiceGoesToTheParentThenComesBack() {
        TweakGroup player = Tweaks.group("entities.player");
        player.intValue("lives", 3);
        TweakGroup enemy = Tweaks.group("entities.enemy");
        enemy.intValue("lives", 1);
        TweakInspectorModel model = new TweakInspectorModel(Engine.current());
        model.choose("entities.player");
        assertTrue(model.isUnfolded("entities"), "its parents unfolded to show it");
        assertTrue(objects(model).contains("entities.player"));

        player.close();
        assertTrue(model.refresh());
        assertEquals("entities", model.shown().path(), "the nearest parent still there");
        assertEquals("entities.player", model.chosenPath(), "the choice is kept");

        TweakGroup back = Tweaks.group("entities.player");
        back.intValue("lives", 3);
        assertTrue(model.refresh());
        assertEquals("entities.player", model.shown().path(), "found again by its path");
        assertEquals(List.of("entities.player.lives"), entryRows(model));

        back.close();
        enemy.close();
        model.refresh();
        assertEquals(TweakTree.OBJECTS, model.shown().path());
    }

    @Test
    void searchKeepsThePathsAndGivesTheFoldsBack() {
        TweakGroup world = Tweaks.group("world");
        world.floatValue("gravity", 1f);
        world.boolValue("debug.zqdraw", false);
        Tweaks.group("level").intValue("size", 3);
        TweakInspectorModel model = new TweakInspectorModel(Engine.current());
        model.choose("world");
        model.toggleSection("world.debug");

        model.setSearch("ZQDRAW");
        assertEquals(List.of(TweakTree.OBJECTS, "world", "world.debug"), objects(model),
                "the paths to the entries found, unfolded");
        assertEquals(List.of("#world.debug", "world.debug.zqdraw"), entryRows(model),
                "the entries found, the folds ignored");

        model.setSearch("");
        assertEquals(List.of(TweakTree.OBJECTS, "world", "level"), objects(model), "the folds of before");
        assertEquals(List.of("world.gravity", "#world.debug"), entryRows(model));
        assertFalse(model.isUnfolded("world.debug"));
    }

    @Test
    void scrollOfEachZone() {
        TweakGroup level = Tweaks.group("level");
        for (int i = 0; i < 30; ++i)
            level.intValue("item" + i, i);
        TweakInspectorModel model = new TweakInspectorModel(Engine.current());
        model.choose("level");
        assertEquals(30, model.entryRows().size());
        assertTrue(model.scrollEntries(5, 10));
        assertEquals(5, model.firstEntry());
        assertTrue(model.scrollEntries(100, 10));
        assertEquals(20, model.firstEntry(), "the last rows fill the zone");
        assertFalse(model.scrollEntries(1, 10));
        assertFalse(model.scrollNodes(3, 10_000), "every node fits: nothing to scroll");
        assertEquals(0, model.firstNode());

        model.choose("level");
        assertEquals(0, model.firstEntry(), "another choice starts at its top");
    }

    @Test
    void refreshWithoutChangeAllocatesNothing() {
        TweakGroup world = Tweaks.group("world");
        FloatTweak gravity = world.floatValue("gravity", 1f);
        TweakInspectorModel model = new TweakInspectorModel(Engine.current());
        int layout = model.layout();
        gravity.set(2f);
        assertFalse(model.refresh(), "a value changed keeps the rows");
        assertEquals(layout, model.layout());
        assertEquals(1, model.tree().find("world").changed());

        Allocations.assertNoAllocationPerOperation(operations -> {
            for (int i = 0; i < operations; ++i)
                model.refresh();
        }, 2_000);
    }

    @Test
    void stateThereAndBackAsJson() {
        TweakGroup world = Tweaks.group("world");
        world.boolValue("debug.draw", false);
        TweakInspectorModel model = new TweakInspectorModel(Engine.current());
        model.choose("world.debug");
        model.toggleSection("world.debug");
        model.toggleNode(TweakTree.SETTINGS);
        model.setSearch("draw");
        model.setSplit(0.5f);

        TweakInspectorModel other = new TweakInspectorModel(Engine.current());
        other.read(model.toJson().toString());
        assertEquals("world.debug", other.chosenPath());
        assertTrue(other.isFolded("world.debug"));
        assertFalse(other.isUnfolded(TweakTree.SETTINGS));
        assertTrue(other.isUnfolded("world"));
        assertEquals("draw", other.search());
        assertEquals(0.5f, other.split());
        assertEquals(model.toJson().toString(), other.toJson().toString());

        other.setSplit(5f);
        assertEquals(TweakInspectorModel.MAX_SPLIT, other.split(), "kept in its bounds");
    }

    @Test
    void stateWrittenAndReadInTheFolderInDebug() throws IOException {
        Tweaks.group("world").boolValue("debug.draw", false);
        PlayerData data = PlayerDataTestAccess.withExecutor(folder, Runnable::run);
        TweakWindowState store = TweakWindowState.Of(EEngineMode.DEBUG, data);
        TweakInspectorModel model = new TweakInspectorModel(Engine.current());
        model.choose("world.debug");
        store.save(model);
        Path file = folder.resolve(TweakWindowState.PATH);
        assertEquals("world.debug", new JSONObject(Files.readString(file, StandardCharsets.UTF_8))
                .getString("chosen"));

        TweakInspectorModel reopened = new TweakInspectorModel(Engine.current());
        TweakWindowState.Of(EEngineMode.DEBUG, data).load(reopened);
        assertEquals("world.debug", reopened.chosenPath());
        assertEquals("world.debug", reopened.shown().path());
    }

    @Test
    void stateUnreadableWarnedAndStartsNew() throws IOException {
        Files.writeString(folder.resolve(TweakWindowState.PATH), "{ not json", StandardCharsets.UTF_8);
        PlayerData data = PlayerDataTestAccess.withExecutor(folder, Runnable::run);
        TweakInspectorModel model = new TweakInspectorModel(Engine.current());
        String fresh = model.toJson().toString();
        TweakWindowState.Of(EEngineMode.DEBUG, data).load(model);
        assertEquals(fresh, model.toJson().toString(), "a new state");
        List<String> warnings = logs.stream().filter(entry -> entry.level() == ELogLevel.WARNING)
                .map(LogEntry::message).collect(Collectors.toList());
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).startsWith(TweakWindowState.PATH), warnings.get(0));

        Files.writeString(folder.resolve(TweakWindowState.PATH), "{\"unfolded\": 3}", StandardCharsets.UTF_8);
        TweakWindowState.Of(EEngineMode.DEBUG, data).load(model);
        assertEquals(fresh, model.toJson().toString(), "a field of another type: nothing taken");
    }

    @Test
    void neitherReadNorWrittenInRelease() throws IOException {
        Files.writeString(folder.resolve(TweakWindowState.PATH), "{\"chosen\": \"@objects\"}",
                StandardCharsets.UTF_8);
        PlayerData data = PlayerDataTestAccess.withExecutor(folder, Runnable::run);
        assertNull(TweakWindowState.Of(EEngineMode.RELEASE, data), "no store in release");
        assertNull(TweakWindowState.Of(EEngineMode.DEBUG, null), "no store without player data");
    }
}
