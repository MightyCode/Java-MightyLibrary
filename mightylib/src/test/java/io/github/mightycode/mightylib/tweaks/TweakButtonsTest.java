package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The buttons of a group: an action of the object run on the main thread of the engine of the group, while listed
@ExtendWith(BareEngineExtension.class)
class TweakButtonsTest {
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
    void pressedOnTheMainThreadRunsAtOnce() {
        AtomicInteger presses = new AtomicInteger();
        TweakGroup group = Tweaks.group("level");
        TweakButton reload = group.button("reload", presses::incrementAndGet).describe("Load the level again");
        assertEquals("level.reload", reload.id());
        assertEquals("reload", reload.name());
        assertEquals(ETweakEntryKind.BUTTON, reload.kind());
        assertEquals("Load the level again", reload.description());
        assertSame(group, reload.group());
        assertTrue(reload.site().contains("TweakButtonsTest"), reload.site());
        assertSame(reload, Tweaks.findEntry("level.reload"));
        assertNull(Tweaks.find("level.reload"), "a button is not a value");

        assertEquals(0, presses.get(), "declared without running");
        assertTrue(reload.press());
        assertEquals(1, presses.get());
        assertNull(reload.lastFailure());
    }

    @Test
    void pressedOnAnotherThreadRunsOnTheMainThread() throws InterruptedException {
        AtomicReference<Thread> ranOn = new AtomicReference<>();
        TweakButton button = Tweaks.group("level").button("reload", () -> ranOn.set(Thread.currentThread()));
        boolean[] pressed = new boolean[1];
        assertNull(MainThreadTestAccess.onOtherThreadOfTheEngine(() -> pressed[0] = button.press()));
        assertTrue(pressed[0], "posted");
        assertNull(ranOn.get(), "not run on the other thread");

        MainThreadTestAccess.processAll();
        assertSame(Thread.currentThread(), ranOn.get(), "run on the main thread of the engine");
    }

    private static final class FakeView implements IView {
        @Override public Engine engine() { return Engine.current(); }
        @Override public WindowContext context() { return null; }
        @Override public Camera2D camera2D() { return null; }
        @Override public Camera3D camera3D() { return null; }
    }

    @Test
    void actionRunInTheViewOfItsDeclaration() {
        IView scene = new FakeView();
        IView window = new FakeView();
        AtomicReference<IView> seen = new AtomicReference<>();
        TweakButton button;
        try (Views.Scope ignored = Views.enter(scene)) {
            button = Tweaks.group("level").button("reload", () -> seen.set(Views.currentOrNull()));
        }
        // Pressed by another window (the debug window of the tweaks), or by a command without view
        try (Views.Scope ignored = Views.enter(window)) {
            assertTrue(button.press());
            assertSame(window, Views.currentOrNull(), "the view of the caller given back");
        }
        assertSame(scene, seen.get());
        seen.set(null);
        assertTrue(button.press());
        assertSame(scene, seen.get());
        assertNull(Views.currentOrNull());
    }

    @Test
    void exceptionReportedAndTheGameGoesOn() {
        AtomicInteger presses = new AtomicInteger();
        TweakButton broken = Tweaks.group("level").button("broken", () -> {
            presses.incrementAndGet();
            throw new IllegalStateException("no level");
        });
        assertFalse(broken.press());
        assertEquals("IllegalStateException: no level", broken.lastFailure());
        assertEquals(1, errors().size());
        assertTrue(errors().get(0).contains("level.broken"), errors().get(0));

        assertFalse(broken.press(), "pressed again: run again");
        assertEquals(2, presses.get());
    }

    @Test
    void buttonOfAClosedGroupDoesNothing() throws InterruptedException {
        AtomicInteger presses = new AtomicInteger();
        TweakGroup group = Tweaks.group("level");
        TweakButton reload = group.button("reload", presses::incrementAndGet);
        group.close();
        assertFalse(reload.press());
        assertEquals(0, presses.get());

        TweakGroup other = Tweaks.group("level");
        TweakButton posted = other.button("reload", presses::incrementAndGet);
        assertNull(MainThreadTestAccess.onOtherThreadOfTheEngine(posted::press));
        other.close();
        MainThreadTestAccess.processAll();
        assertEquals(0, presses.get(), "closed before its frame");
    }

    @Test
    void buttonOfAGroupNeverListedDoesNothing() throws InterruptedException {
        AtomicInteger presses = new AtomicInteger();
        TweakButton[] button = new TweakButton[1];
        assertNull(MainThreadTestAccess.onOtherThreadOfTheEngine(
                () -> button[0] = Tweaks.group("level").button("reload", presses::incrementAndGet)));
        assertFalse(button[0].press());
        assertEquals(0, presses.get());
    }
}
