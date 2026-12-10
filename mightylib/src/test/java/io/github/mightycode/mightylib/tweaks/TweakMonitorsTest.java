package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The monitors of a group: values of the object observed, read only, read when shown, never in the file of the changes
@ExtendWith(BareEngineExtension.class)
class TweakMonitorsTest {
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

    private List<String> errors() {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.ERROR && entry.category().equals("tweaks"))
                .map(LogEntry::message).collect(Collectors.toList());
    }

    @Test
    void eachTypeReadInTheFormatOfItsTweak() {
        TweakGroup group = Tweaks.group("mover");
        double[] speed = {1.5};
        int[] bounces = {3};
        boolean[] frozen = {false};
        String[] state = {"walk"};

        TweakMonitor speedMonitor = group.watchFloat("speed", () -> speed[0]).describe("Pixels per tick");
        TweakMonitor bouncesMonitor = group.watchInt("bounces", () -> bounces[0]);
        TweakMonitor frozenMonitor = group.watchBool("frozen", () -> frozen[0]);
        TweakMonitor stateMonitor = group.watchText("state.name", () -> state[0]);

        assertEquals(ETweakType.FLOAT, speedMonitor.type());
        assertEquals(ETweakType.INT, bouncesMonitor.type());
        assertEquals(ETweakType.BOOL, frozenMonitor.type());
        assertEquals(ETweakType.STRING, stateMonitor.type());
        assertEquals(ETweakEntryKind.MONITOR, speedMonitor.kind());
        assertEquals("mover.speed", speedMonitor.id());
        assertEquals("speed", speedMonitor.name());
        assertEquals("mover.state.name", stateMonitor.id());
        assertEquals("name", stateMonitor.name());
        assertSame(group, speedMonitor.group());
        assertEquals("Pixels per tick", speedMonitor.description());
        assertNotNull(speedMonitor.site());
        assertTrue(speedMonitor.site().contains("TweakMonitorsTest"), speedMonitor.site());

        assertEquals("1.5", speedMonitor.text());
        assertEquals("3", bouncesMonitor.text());
        assertEquals("false", frozenMonitor.text());
        assertEquals("walk", stateMonitor.text());

        speed[0] = 15;
        bounces[0] = -2;
        frozen[0] = true;
        state[0] = "jump";
        assertEquals("15", speedMonitor.text(), "the format of a float tweak");
        assertEquals("-2", bouncesMonitor.text());
        assertEquals("true", frozenMonitor.text());
        assertEquals("jump", stateMonitor.text());
    }

    @Test
    void vectorAndColorReadInTheObjectGiven() {
        TweakGroup group = Tweaks.group("mover");
        Vector2f position = new Vector2f(1, 2.5f);
        Color4f tint = new Color4f(1, 0.5f, 0, 1);
        TweakMonitor positionMonitor = group.watchVector2("position", position);
        TweakMonitor tintMonitor = group.watchColor("tint", tint);
        assertEquals(ETweakType.VECTOR2, positionMonitor.type());
        assertEquals(ETweakType.COLOR, tintMonitor.type());
        assertEquals("1 2.5", positionMonitor.text());
        assertEquals("1 0.5 0 1", tintMonitor.text());

        position.set(-3, 4);
        tint.set(0, 0, 1, 0.25f);
        assertEquals("-3 4", positionMonitor.text(), "the object is read, not copied");
        assertEquals("0 0 1 0.25", tintMonitor.text());
    }

    @Test
    void readOnlyWhenShown() {
        AtomicInteger reads = new AtomicInteger();
        TweakMonitor monitor = Tweaks.group("mover").watchInt("reads", reads::incrementAndGet);
        assertEquals(0, reads.get(), "declared without being read");
        assertEquals("1", monitor.text());
        assertEquals(1, reads.get());
    }

    @Test
    void neverAValue() {
        TweakGroup group = Tweaks.group("mover");
        TweakMonitor monitor = group.watchFloat("speed", () -> 1);
        assertSame(monitor, group.findEntry("speed"));
        assertNull(group.find("speed"), "a monitor is not a value");
        assertNull(Tweaks.find("mover.speed"));
        assertSame(monitor, Tweaks.findEntry("mover.speed"));
        assertTrue(group.tweaks().isEmpty());
        assertFalse(Tweaks.all().stream().anyMatch(tweak -> tweak.id().equals("mover.speed")));
    }

    @Test
    void nameTakenByAnotherEntryRefused() {
        TweakGroup group = Tweaks.group("mover");
        group.floatValue("speed", 1f);
        group.watchInt("bounces", () -> 0);
        group.button("respawn", () -> { });

        IllegalStateException value = assertThrows(IllegalStateException.class,
                () -> group.watchFloat("speed", () -> 1));
        assertTrue(value.getMessage().contains("value speed"), value.getMessage());
        assertThrows(IllegalStateException.class, () -> group.watchInt("bounces", () -> 1));
        assertThrows(IllegalStateException.class, () -> group.intValue("bounces", 1));
        assertThrows(IllegalStateException.class, () -> group.watchBool("respawn", () -> true));
        assertThrows(IllegalArgumentException.class, () -> group.watchInt("Bounces", () -> 1));
        assertThrows(NullPointerException.class, () -> group.watchVector2("position", null));
    }

    @Test
    void functionThatThrowsReportedOnce() {
        boolean[] fail = {true};
        TweakMonitor monitor = Tweaks.group("mover").watchInt("broken", () -> {
            if (fail[0])
                throw new IllegalStateException("no body");
            return 4;
        });
        assertEquals("error: no body", monitor.text());
        assertEquals("error: no body", monitor.text());
        assertEquals(1, errors().size(), "reported once: " + errors());
        assertTrue(errors().get(0).contains("mover.broken"), errors().get(0));

        fail[0] = false;
        assertEquals("4", monitor.text());
        fail[0] = true;
        monitor.text();
        assertEquals(2, errors().size(), "reported again after a read that succeeded");
    }

    @Test
    void neverInTheFileOfTheChanges() throws IOException {
        TweakFile file = TweakFile.Open(Engine.current(), PlayerDataTestAccess.withExecutor(folder, Runnable::run));
        try {
            TweakGroup group = Tweaks.group("mover");
            FloatTweak speed = group.floatValue("speed", 1f);
            group.watchFloat("observed", () -> 7);
            group.button("respawn", () -> { });
            speed.set(2f);
            String content = Files.readString(folder.resolve(TweakFile.PATH), StandardCharsets.UTF_8);
            assertTrue(content.contains("mover.speed = 2"), content);
            assertFalse(content.contains("observed"), content);
            assertFalse(content.contains("respawn"), content);
        } finally {
            file.close();
        }
    }
}
