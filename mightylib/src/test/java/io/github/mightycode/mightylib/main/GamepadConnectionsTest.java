package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.ILogListener;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The one joystick callback of the process, told to each engine with its engine activated, without GLFW
class GamepadConnectionsTest {
    private static final class FakeHook implements GamepadConnections.IHook {
        MainAccess.IGamepadConnectionListener installed;
        int installs;
        int uninstalls;

        @Override
        public void install(MainAccess.IGamepadConnectionListener dispatcher) {
            installed = dispatcher;
            ++installs;
        }

        @Override
        public void uninstall() {
            installed = null;
            ++uninstalls;
        }
    }

    private final FakeHook hook = new FakeHook();
    private final GamepadConnections connections = new GamepadConnections(hook);

    @Test
    void eachListenerIsToldWithItsEngineActivated() {
        Engine first = new Engine(new EngineConfig());
        Engine second = new Engine(new EngineConfig());
        List<String> told = new ArrayList<>();

        connections.subscribe(first, (jid, connected) -> {
            assertSame(first, Engine.current());
            assertSame(first, Views.current());
            told.add("first " + jid + " " + connected);
        });
        connections.subscribe(second, (jid, connected) -> {
            assertSame(second, Engine.current());
            told.add("second " + jid + " " + connected);
        });
        // One GLFW callback for the process
        assertEquals(1, hook.installs);

        hook.installed.changed(2, true);
        assertEquals(List.of("first 2 true", "second 2 true"), told);
        // The engines are not left bound
        assertNull(Engine.currentOrNull());
        assertNull(Views.currentOrNull());
    }

    @Test
    void theCallbackIsRemovedWithTheLastListener() {
        List<String> told = new ArrayList<>();
        Runnable first = connections.subscribe(null, (jid, connected) -> told.add("first"));
        Runnable second = connections.subscribe(null, (jid, connected) -> told.add("second"));

        first.run();
        // Twice does nothing
        first.run();
        assertEquals(0, hook.uninstalls);
        hook.installed.changed(0, false);
        assertEquals(List.of("second"), told);

        second.run();
        assertEquals(1, hook.uninstalls);
        assertEquals(0, connections.listeners());

        // Installed again for the next one
        connections.subscribe(null, (jid, connected) -> {});
        assertEquals(2, hook.installs);
    }

    @Test
    void aListenerThatThrowsIsAnErrorAndTheOthersAreStillTold() {
        Engine engine = new Engine(new EngineConfig());
        List<String> told = new ArrayList<>();
        connections.subscribe(engine, (jid, connected) -> {
            throw new IllegalStateException("broken listener");
        });
        connections.subscribe(null, (jid, connected) -> told.add("after"));

        List<LogEntry> problems = new ArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.ERROR)
                problems.add(entry);
        };
        Logger.AddListener(listener);
        try {
            hook.installed.changed(1, true);
        } finally {
            Logger.RemoveListener(listener);
        }

        assertEquals(List.of("after"), told);
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).message().contains("gamepad"), problems.get(0).message());
        assertNull(Engine.currentOrNull());
    }
}
