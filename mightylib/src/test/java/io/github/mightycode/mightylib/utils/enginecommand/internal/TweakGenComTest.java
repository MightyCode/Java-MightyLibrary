package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.tweaks.BoolTweak;
import io.github.mightycode.mightylib.tweaks.EnumTweak;
import io.github.mightycode.mightylib.tweaks.FloatTweak;
import io.github.mightycode.mightylib.tweaks.StringTweak;
import io.github.mightycode.mightylib.tweaks.TweakGroup;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.ICommandSource;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.ref.Reference;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The command tweak: list, get, set, reset, completion, level. The globals last for the process: declared once
@ExtendWith(BareEngineExtension.class)
class TweakGenComTest {
    enum EShape { SQUARE, CIRCLE, TRIANGLE }

    private static final FloatTweak SPEED = Tweaks.floatValue("tweakcom:player.speed", 15f).range(0f, 40f)
            .describe("Run speed, tiles by second");
    private static final BoolTweak DEBUG = Tweaks.boolValue("tweakcom:player.debug", false);
    private static final EnumTweak<EShape> SHAPE = Tweaks.enumValue("tweakcom:shape", EShape.SQUARE);
    private static final StringTweak TITLE = Tweaks.stringValue("tweakcom:title", "Hello");

    private Commands commands;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new TweakGenCom(), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
    }

    private CommandResult run(String line) {
        CommandResult result = commands.execute(line);
        assertTrue(result.isSuccess(), line + ": " + result.getMessage());
        return result;
    }

    @Test
    void listsThePlaceGivenByTheGroup() {
        TweakGroup group = Tweaks.group("listed.script").declaringAt("scripts/mover.lua:3");
        group.floatValue("speed", 9f);
        try {
            CommandResult result = run("tweak list listed.script");
            assertEquals("1 value\n  listed.script.speed = 9  [float]  scripts/mover.lua:3", result.getMessage());
            assertEquals("scripts/mover.lua:3",
                    result.getData().getJSONArray("tweaks").getJSONObject(0).getString("site"));
        } finally {
            group.close();
        }
    }

    @Test
    void listsTheValuesOfTheFilter() {
        CommandResult result = run("tweak list tweakcom:player");
        assertEquals("2 values\n  tweakcom:player.speed = 15  [float 0..40]  " + SPEED.site()
                + "\n  tweakcom:player.debug = false  [bool]  " + DEBUG.site(), result.getMessage());
        JSONObject speed = result.getData().getJSONArray("tweaks").getJSONObject(0);
        assertEquals("tweakcom:player.speed", speed.getString("id"));
        assertEquals("float", speed.getString("type"));
        assertEquals("15", speed.getString("value"));
        assertEquals("0..40", speed.getString("constraints"));
        assertEquals("Run speed, tiles by second", speed.getString("description"));
        assertTrue(speed.getString("site").startsWith("TweakGenComTest.java:"), speed.getString("site"));
    }

    @Test
    void setThenListTheChanges() {
        CommandResult set = run("tweak set tweakcom:player.speed 13.5");
        assertEquals("tweakcom:player.speed = 13.5 (was 15, default 15)", set.getMessage());
        assertEquals(13.5f, SPEED.get());

        CommandResult changed = run("tweak list --changed");
        assertEquals("1 value changed\n* tweakcom:player.speed = 13.5 (default 15)  [float 0..40]  " + SPEED.site(),
                changed.getMessage(), "only this engine's changes");

        run("tweak reset tweakcom:player.speed");
        assertEquals(15f, SPEED.get());
        assertEquals("tweakcom:player.debug already has its default false",
                run("tweak reset tweakcom:player.debug").getMessage());
    }

    @Test
    void getGivesTheDetail() {
        CommandResult result = run("tweak get tweakcom:player.speed");
        assertEquals("tweakcom:player.speed = 15\ndefault 15, float 0..40\nRun speed, tiles by second\ndeclared at "
                + SPEED.site(), result.getMessage());
        assertFalse(result.getData().getBoolean("changed"));
    }

    @Test
    void valueOutOfTheBoundsRefusedWithItsReason() {
        CommandResult result = commands.execute("tweak set tweakcom:player.speed 41");
        assertFalse(result.isSuccess());
        assertEquals("tweakcom:player.speed: Expected a number between 0 and 40, got ->41<-", result.getMessage());
        assertEquals(15f, SPEED.get());

        CommandResult unknown = commands.execute("tweak set tweakcom:none 1");
        assertFalse(unknown.isSuccess());
    }

    @Test
    void eachTypeSetAsText() {
        run("tweak set tweakcom:player.debug TRUE");
        assertTrue(DEBUG.get());
        run("tweak set tweakcom:shape circle");
        assertEquals(EShape.CIRCLE, SHAPE.get());
        run("tweak set tweakcom:title two words");
        assertEquals("two words", TITLE.get());
    }

    @Test
    void resetAll() {
        SPEED.set(20f);
        DEBUG.set(true);
        CommandResult result = run("tweak reset --all");
        assertEquals("Reset: tweakcom:player.speed, tweakcom:player.debug", result.getMessage());
        assertFalse(SPEED.isChanged());
        assertFalse(DEBUG.isChanged());
        assertEquals("No value changed", run("tweak reset --all").getMessage());
        assertFalse(commands.execute("tweak reset").isSuccess(), "an identifier or --all");
    }

    @Test
    void valuesOfTheGroups() {
        TweakGroup world = Tweaks.group("world");
        FloatTweak gravity = world.floatValue("gravity", 60f);
        run("tweak set world.gravity 30");
        assertEquals(30f, gravity.get());

        JSONArray listed = run("tweak list world.").getData().getJSONArray("tweaks");
        assertEquals(1, listed.length());
        assertEquals("world", listed.getJSONObject(0).getString("group"));

        world.close();
        assertFalse(commands.execute("tweak get world.gravity").isSuccess(), "a closed group is not listed");
    }

    @Test
    void completesTheIdentifiersAndTheValues() {
        List<String> ids = commands.complete("tweak set tweakcom:player.").getCandidates();
        assertEquals(List.of("tweakcom:player.debug", "tweakcom:player.speed"), sorted(ids));
        assertEquals(List.of("CIRCLE", "SQUARE", "TRIANGLE"),
                sorted(commands.complete("tweak set tweakcom:shape ").getCandidates()));
        assertEquals(List.of("false", "true"),
                sorted(commands.complete("tweak set tweakcom:player.debug ").getCandidates()));
        assertEquals(List.of("15"), commands.complete("tweak set tweakcom:player.speed ").getCandidates());
    }

    @Test
    void treeOfTheNodes() {
        TweakGroup world = Tweaks.group("world");
        world.floatValue("gravity", 60f);
        world.boolValue("debug.draw", false);
        world.watchInt("bodies", () -> 4);
        world.button("respawn", () -> { });
        run("tweak set world.gravity 30");
        run("tweak set tweakcom:player.debug true");

        CommandResult all = run("tweak tree");
        JSONArray sections = all.getData().getJSONArray("sections");
        assertEquals("@settings", sections.getJSONObject(0).getString("path"));
        assertEquals("@objects", sections.getJSONObject(1).getString("path"));
        assertTrue(all.getMessage().contains("Objects  (1 changed)"), all.getMessage());

        CommandResult node = run("tweak tree world");
        assertEquals("world  (1 changed)\n"
                + "  * gravity = 30 (default 60)\n"
                + "    bodies -> 4\n"
                + "    [respawn]\n"
                + "  debug\n"
                + "      draw = false", node.getMessage());
        JSONObject data = node.getData().getJSONObject("node");
        assertEquals("world", data.getString("group"));
        assertEquals(1, data.getInt("changed"));
        JSONArray entries = data.getJSONArray("entries");
        assertEquals(List.of("value", "monitor", "button"), List.of(entries.getJSONObject(0).getString("kind"),
                entries.getJSONObject(1).getString("kind"), entries.getJSONObject(2).getString("kind")));
        assertEquals("gravity", entries.getJSONObject(0).getString("name"));
        assertEquals("4", entries.getJSONObject(1).getString("value"));
        assertEquals("world.debug", data.getJSONArray("children").getJSONObject(0).getString("path"));

        JSONObject shallow = run("tweak tree world --depth 0").getData().getJSONObject("node");
        JSONObject child = shallow.getJSONArray("children").getJSONObject(0);
        assertTrue(child.getBoolean("more"));
        assertFalse(child.has("entries"));

        CommandResult settings = run("tweak tree tweakcom:");
        assertTrue(settings.getMessage().startsWith("tweakcom  (1 changed)\n"), settings.getMessage());

        CommandResult searched = run("tweak tree --search \"tiles by second\"");
        assertTrue(searched.getMessage().contains("speed = 15"), searched.getMessage());
        assertFalse(searched.getMessage().contains("gravity"), searched.getMessage());
        assertFalse(searched.getMessage().contains("debug"), searched.getMessage());

        assertFalse(commands.execute("tweak tree nonode").isSuccess());
        run("tweak reset world.gravity");
        run("tweak reset tweakcom:player.debug");
    }

    // A group "level" shown by the commands, held until they are done (a GC before would collect it while shown),
    // then only by the reference returned
    private WeakReference<TweakGroup> showForgottenGroup() {
        TweakGroup level = Tweaks.group("level");
        WeakReference<TweakGroup> forgotten = new WeakReference<>(level);
        level.button("reload", () -> { });
        run("tweak tree level");
        run("tweak press level.reload");
        commands.complete("tweak reset ");
        Reference.reachabilityFence(level);
        return forgotten;
    }

    // The tree of a command is never kept: a group never closed is collected after the commands that showed it, and
    // the version of the tree tells the pages when the set changed
    @Test
    void treeOfTheCommandsKeepsNoGroup() throws InterruptedException {
        TweakGroup world = Tweaks.group("world");
        world.floatValue("gravity", 60f);
        int version = run("tweak tree").getData().getInt("version");
        assertEquals(version, run("tweak tree world").getData().getInt("version"), "the same set");
        world.watchInt("bodies", () -> 4);
        assertNotEquals(version, run("tweak tree").getData().getInt("version"), "an entry declared");

        WeakReference<TweakGroup> forgotten = showForgottenGroup();
        for (int i = 0; i < 50 && forgotten.get() != null; ++i) {
            System.gc();
            Thread.sleep(10);
        }
        assertNull(forgotten.get(), "the group shown by the commands was collected");
        assertTrue(run("tweak tree").getMessage().contains("world"));
        assertFalse(run("tweak tree").getMessage().contains("level"));
        world.close();
    }

    @Test
    void resetOfANode() {
        TweakGroup world = Tweaks.group("world");
        FloatTweak gravity = world.floatValue("gravity", 60f);
        BoolTweak draw = world.boolValue("debug.draw", false);
        gravity.set(1f);
        draw.set(true);
        run("tweak set tweakcom:player.speed 3");

        CommandResult debug = run("tweak reset world.debug");
        assertEquals("Reset: world.debug.draw", debug.getMessage());
        assertFalse(draw.isChanged());
        assertTrue(gravity.isChanged());

        draw.set(true);
        run("tweak reset world");
        assertFalse(gravity.isChanged());
        assertFalse(draw.isChanged(), "the values of the children too");
        assertEquals("No value changed under world", run("tweak reset world").getMessage());

        run("tweak reset @settings");
        assertFalse(SPEED.isChanged());
        assertTrue(commands.complete("tweak reset world").getCandidates().containsAll(
                List.of("world", "world.debug", "world.gravity")));
    }

    @Test
    void monitorsReadAndButtonsPressed() {
        TweakGroup level = Tweaks.group("level");
        int[] presses = {0};
        level.watchFloat("time", () -> 1.5).describe("Seconds in the level");
        level.button("reload", () -> ++presses[0]);
        level.button("broken", () -> {
            throw new IllegalStateException("no level");
        });

        CommandResult get = run("tweak get level.time");
        assertEquals("level.time -> 1.5\nmonitor, float\nSeconds in the level\ndeclared at "
                + level.findEntry("time").site(), get.getMessage());
        assertEquals("monitor", get.getData().getString("kind"));
        assertEquals("1.5", get.getData().getString("value"));

        CommandResult set = commands.execute("tweak set level.time 3");
        assertFalse(set.isSuccess());
        assertTrue(set.getMessage().contains("read only"), set.getMessage());
        CommandResult setButton = commands.execute("tweak set level.reload 3");
        assertFalse(setButton.isSuccess());
        assertTrue(setButton.getMessage().contains("tweak press"), setButton.getMessage());
        assertFalse(commands.execute("tweak reset level.time").isSuccess());

        assertEquals("level.reload pressed", run("tweak press level.reload").getMessage());
        assertEquals(1, presses[0]);
        CommandResult broken = commands.execute("tweak press level.broken");
        assertFalse(broken.isSuccess());
        assertEquals("level.broken failed: IllegalStateException: no level", broken.getMessage());
        assertFalse(commands.execute("tweak press level.time").isSuccess(), "not a button");
        assertEquals(List.of("level.broken", "level.reload"),
                sorted(commands.complete("tweak press level.").getCandidates()));

        CommandResult list = run("tweak list level.");
        assertTrue(list.getMessage().startsWith("0 values, 1 monitor, 2 buttons\n"), list.getMessage());
        assertEquals("monitor", list.getData().getJSONArray("tweaks").getJSONObject(0).getString("kind"));
        assertEquals("value", run("tweak list tweakcom:shape").getData().getJSONArray("tweaks").getJSONObject(0)
                .getString("kind"));
        assertTrue(commands.complete("tweak set level.").getCandidates().isEmpty(), "set completes the values only");

        level.close();
        assertFalse(commands.execute("tweak press level.reload").isSuccess(), "a closed group is not listed");
    }

    private static List<String> sorted(List<String> values) {
        List<String> copy = new ArrayList<>(values);
        Collections.sort(copy);
        return copy;
    }

    // The window needs one of the engine: refused by its condition, nothing opened
    @Test
    void noWindowWithoutWindow() {
        CommandResult result = commands.execute("tweak window");
        assertFalse(result.isSuccess());
    }

    @Test
    void noFileOfTheChangesWithoutDebugStart() {
        assertEquals("No file of the changes: debug mode only", run("tweak changes").getMessage());
    }

    @Test
    void absentBelowTheDevelopperLevel() {
        ICommandSource user = ICommandSource.Named("user", ECommandLevel.USER);
        CommandResult asUser = commands.execute("tweak", user);
        CommandResult unknown = commands.execute("nocommand", user);
        assertFalse(asUser.isSuccess());
        assertEquals(unknown.getMessage().replace("nocommand", "tweak"), asUser.getMessage());
        assertTrue(commands.complete("twe", user).isEmpty());
    }
}
