package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The one monitor callback of the process, told to each engine with its engine activated, without GLFW
class MonitorConnectionsTest {
    private static final class FakeHook implements MonitorConnections.IHook {
        MonitorConnections.IListener installed;
        int installs;
        int uninstalls;

        @Override
        public void install(MonitorConnections.IListener dispatcher) {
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
    private final MonitorConnections connections = new MonitorConnections(hook);

    @Test
    void eachEngineIsToldUntilItStops() {
        Engine first = new Engine(new EngineConfig());
        Engine second = new Engine(new EngineConfig());
        List<String> told = new ArrayList<>();
        Runnable stopFirst = connections.subscribe(first, (monitor, connected) -> {
            assertSame(first, Engine.current());
            told.add("first " + monitor + " " + connected);
        });
        Runnable stopSecond = connections.subscribe(second, (monitor, connected) -> {
            assertSame(second, Engine.current());
            told.add("second " + monitor + " " + connected);
        });
        assertEquals(1, hook.installs);

        hook.installed.changed(12, false);
        assertEquals(List.of("first 12 false", "second 12 false"), told);
        assertNull(Engine.currentOrNull());

        stopFirst.run();
        // Twice does nothing
        stopFirst.run();
        assertEquals(0, hook.uninstalls);
        told.clear();
        hook.installed.changed(13, true);
        assertEquals(List.of("second 13 true"), told);

        stopSecond.run();
        assertEquals(1, hook.uninstalls);
        assertEquals(0, connections.listeners());
    }

    @Test
    void aListenerThatThrowsIsAnErrorAndTheOthersAreStillTold() {
        List<String> told = new ArrayList<>();
        connections.subscribe(new Engine(new EngineConfig()), (monitor, connected) -> {
            throw new IllegalStateException("broken listener");
        });
        connections.subscribe(null, (monitor, connected) -> told.add("after"));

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
        assertTrue(problems.get(0).message().contains("monitor"), problems.get(0).message());
    }
}
