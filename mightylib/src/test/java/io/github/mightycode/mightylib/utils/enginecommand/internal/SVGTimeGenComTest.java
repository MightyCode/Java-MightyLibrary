package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGAnimationRegistry;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The command svg-time: every player of SVG animations of the engine paused at a time, then playing again
class SVGTimeGenComTest {
    private final SVGAnimationRegistry registry = new SVGAnimationRegistry();
    private final List<String> calls = new ArrayList<>();
    // Held strongly by the test: the registry keeps it weakly
    private final SVGAnimationRegistry.IPlayer player = new SVGAnimationRegistry.IPlayer() {
        @Override
        public boolean isRunning() {
            return true;
        }

        @Override
        public void debugSeek(float seconds) {
            calls.add("seek " + seconds);
        }

        @Override
        public void debugResume() {
            calls.add("resume");
        }
    };

    private CommandResult execute(String line) {
        Commands commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new SVGTimeGenCom(() -> registry), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
        return commands.execute(line);
    }

    @Test
    void holdsAndResumesEveryPlayer() {
        registry.register(player);
        CommandResult held = execute("svg-time 1.5");
        assertTrue(held.isSuccess(), held.getMessage());
        assertEquals("SVG animations: 1 players paused at 1.5 s", held.getMessage());
        assertEquals(List.of("seek 1.5"), calls);
        assertEquals(1.5, held.getData().getDouble("held"), 1e-6);
        assertEquals("SVG animations: 1 players, 1 running, held at 1.5 s", execute("svg-time").getMessage());

        CommandResult resumed = execute("svg-time resume");
        assertTrue(resumed.isSuccess(), resumed.getMessage());
        assertEquals(List.of("seek 1.5", "resume"), calls);
        assertTrue(resumed.getData().isNull("held"));
        assertFalse(execute("svg-time -1").isSuccess(), "a negative time");
        assertFalse(execute("svg-time soon").isSuccess());
    }
}
