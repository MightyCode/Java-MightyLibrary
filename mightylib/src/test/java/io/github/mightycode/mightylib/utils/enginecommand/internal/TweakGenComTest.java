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
