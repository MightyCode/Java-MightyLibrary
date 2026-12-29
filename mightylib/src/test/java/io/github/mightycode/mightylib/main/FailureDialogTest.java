package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The message of a failure for the player, without SDL: the box is replaced
class FailureDialogTest {
    private static final Path LOG = Path.of("logs", "latest.log");

    private static String message(int status, Path logFile) {
        return FailureDialog.Message(new EngineFailure("Tanks", status, null, logFile, null));
    }

    @Test
    void aDisplayThatIsMissingGivesTheAdviceOfTheDriver() {
        for (int status : new int[] {ListError.LIBRARIES_LOAD_FAIL, ListError.WINDOW_CREATION_FAIL}) {
            String message = message(status, LOG);
            assertTrue(message.startsWith("Tanks could not start."), message);
            assertTrue(message.contains("OpenGL 3.3") && message.contains("driver"), message);
            assertTrue(message.endsWith(LOG.toString()), message);
        }
    }

    @Test
    void anotherFailureIsAnError() {
        for (int status : new int[] {ListError.PLUGIN_REGISTRATION_FAIL, ListError.SERVICE_FAIL,
                ListError.UNCAUGHT_EXCEPTION}) {
            String message = message(status, LOG);
            assertTrue(message.startsWith("Tanks has stopped because of an error."), message);
            assertFalse(message.contains("OpenGL"), message);
            assertTrue(message.endsWith(LOG.toString()), message);
        }
    }

    @Test
    void withoutLogFileNoneIsNamed() {
        assertEquals("Tanks has stopped because of an error.", message(ListError.UNCAUGHT_EXCEPTION, null));
    }

    // The warnings of a dialog shown by this box
    private static List<String> warningsOf(FailureDialog.IMessageBox box) {
        List<String> warnings = new ArrayList<>();
        ILogListener listener = entry -> {
            assertEquals(ELogLevel.WARNING, entry.level());
            warnings.add(entry.message());
        };
        Logger.AddListener(listener);
        try {
            new FailureDialog(box).failed(new EngineFailure("Tanks", ListError.UNCAUGHT_EXCEPTION, null, LOG, null));
        } finally {
            Logger.RemoveListener(listener);
        }
        return warnings;
    }

    @Test
    void theBoxHasTheNameOfTheGameAndTheMessage() {
        List<String> shown = new ArrayList<>();
        assertEquals(List.of(), warningsOf((title, message) -> {
            shown.add(title);
            shown.add(message);
            return null;
        }));
        assertEquals(List.of("Tanks", message(ListError.UNCAUGHT_EXCEPTION, LOG)), shown);
    }

    // Refused by SDL, or SDL missing: a warning, never a second failure
    @Test
    void aBoxThatCannotBeShownIsAWarning() {
        List<String> refused = warningsOf((title, message) -> "no display");
        assertEquals(1, refused.size());
        assertTrue(refused.get(0).endsWith("no display"), refused.get(0));

        List<String> missing = warningsOf((title, message) -> {
            throw new UnsatisfiedLinkError("no SDL3");
        });
        assertEquals(1, missing.size());
        assertTrue(missing.get(0).contains("no SDL3"), missing.get(0));
    }
}
