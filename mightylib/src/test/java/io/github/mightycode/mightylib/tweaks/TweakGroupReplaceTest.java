package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

// A group replaced by the next version of its object (a script reloaded): the values changed kept by the values of
// the same name and type, the defaults of the new declarations, the names gone, the place given by the caller
@ExtendWith(BareEngineExtension.class)
class TweakGroupReplaceTest {
    @TempDir
    Path folder;

    private TweakFile file;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
    }

    @AfterEach
    void tearDown() {
        if (file != null)
            file.close();
    }

    @Test
    void aValueChangedIsKeptAndTheDefaultFollowsTheDeclaration() {
        TweakGroup first = Tweaks.group("script.mover");
        FloatTweak speed = first.floatValue("speed", 9f);
        IntTweak lives = first.intValue("lives", 3);
        BoolTweak fly = first.boolValue("fly", false);
        first.floatValue("gone", 1f).set(2f);
        speed.set(12f);
        fly.set(true);

        TweakGroup next = first.replace();
        assertFalse(first.isListed(), "the group replaced is closed");
        assertEquals("script.mover", next.name(), "the same name");
        FloatTweak speedAgain = next.floatValue("speed", 10f);
        IntTweak livesAgain = next.intValue("lives", 5);
        // The type changed: its default
        StringTweak flyAgain = next.stringValue("fly", "no");

        assertEquals(12f, speedAgain.get(), "the value changed by hand is kept");
        assertEquals(5, livesAgain.get(), "a value not changed follows the new default");
        assertEquals("no", flyAgain.get());
        assertNull(next.find("gone"), "a name not declared again is gone");

        speedAgain.reset();
        assertEquals(10f, speedAgain.get(), "reset gives the new default");
        assertEquals(3, lives.get(), "the group replaced keeps its values");
        next.close();
    }

    @Test
    void aValueEqualToTheNewDefaultIsTheDefault() {
        TweakGroup first = Tweaks.group("script.equal");
        first.floatValue("speed", 9f).set(12f);

        TweakGroup next = first.replace();
        FloatTweak speed = next.floatValue("speed", 12f);
        assertFalse(speed.isChanged());
        next.close();
    }

    @Test
    void aValueSetAfterTheReplacementIsNotTakenBackByNewBounds() {
        TweakGroup first = Tweaks.group("script.later");
        first.floatValue("speed", 9f).set(12f);

        TweakGroup next = first.replace();
        FloatTweak speed = next.floatValue("speed", 9f);
        speed.set(15f);
        speed.range(0f, 20f);

        assertEquals(15f, speed.get(), "the value set by hand stays");
        next.close();
    }

    @Test
    void aValueOutOfTheNewBoundsStartsFromItsDefault() {
        TweakGroup first = Tweaks.group("script.bounds");
        first.floatValue("speed", 9f).set(30f);
        first.intValue("count", 1).set(4);

        TweakGroup next = first.replace();
        FloatTweak speed = next.floatValue("speed", 9f).range(0f, 20f);
        IntTweak count = next.intValue("count", 1).range(0, 10);
        assertEquals(9f, speed.get());
        assertEquals(4, count.get(), "inside the bounds: kept");
        next.close();
    }

    @Test
    void theFileOfTheChangesFollowsTheGroupReplaced() throws IOException {
        file = TweakFile.Open(Engine.current(), PlayerDataTestAccess.withExecutor(folder, Runnable::run));
        TweakGroup first = Tweaks.group("script.filed");
        first.floatValue("speed", 9f).set(12f);
        Path text = folder.resolve(TweakFile.PATH);
        assertTrue(Files.readString(text, StandardCharsets.UTF_8).contains("script.filed.speed = 12   # default 9"));

        TweakGroup next = first.replace();
        FloatTweak speed = next.floatValue("speed", 10f);
        assertEquals(12f, speed.get());
        speed.set(14f);
        assertTrue(Files.readString(text, StandardCharsets.UTF_8).contains("script.filed.speed = 14   # default 10"));
        speed.reset();
        assertFalse(Files.exists(text), "back to the default: no line");
        next.close();
    }

    @Test
    void aGroupReplacedTakesItsPlaceBack() throws IOException {
        file = TweakFile.Open(Engine.current(), PlayerDataTestAccess.withExecutor(folder, Runnable::run));
        TweakGroup first = Tweaks.group("script.back");
        FloatTweak speed = first.floatValue("speed", 9f);
        speed.set(12f);
        first.floatValue("jump", 2f).set(30f);
        Path text = folder.resolve(TweakFile.PATH);

        // The next version takes one value as its default (its line goes) and refuses the other
        TweakGroup next = first.replace();
        next.floatValue("speed", 12f);
        next.floatValue("jump", 2f).range(0f, 10f);
        assertFalse(Files.readString(text, StandardCharsets.UTF_8).contains("script.back.speed"));

        first.takeBack(next);
        assertTrue(first.isListed());
        assertFalse(next.isListed());
        assertSame(speed, Tweaks.find("script.back.speed"));
        assertEquals(12f, speed.get());
        String after = Files.readString(text, StandardCharsets.UTF_8);
        assertTrue(after.contains("script.back.speed = 12   # default 9"), after);
        assertTrue(after.contains("script.back.jump = 30   # default 2"), after);

        // The file follows the group again
        speed.set(14f);
        first.floatValue("other", 1f).set(3f);
        after = Files.readString(text, StandardCharsets.UTF_8);
        assertTrue(after.contains("script.back.speed = 14") && after.contains("script.back.other = 3"), after);
        first.close();
    }

    @Test
    void thePlaceGivenIsTheSiteOfTheDeclarations() {
        TweakGroup group = Tweaks.group("script.placed").declaringAt("scripts/mover.lua:3");
        FloatTweak speed = group.floatValue("speed", 9f);
        TweakMonitor watched = group.watchFloat("height", () -> 1.0);
        TweakButton jump = group.button("jump", () -> { });
        assertEquals("scripts/mover.lua:3", speed.site());
        assertEquals("scripts/mover.lua:3", watched.site());
        assertEquals("scripts/mover.lua:3", jump.site());

        TweakGroup next = group.replace();
        assertEquals("scripts/mover.lua:3", next.floatValue("speed", 9f).site(), "kept by the group that replaces");
        next.declaringAt(null);
        assertTrue(next.floatValue("other", 1f).site().startsWith("TweakGroupReplaceTest.java:"),
                next.find("other").site());
        next.close();
    }
}
