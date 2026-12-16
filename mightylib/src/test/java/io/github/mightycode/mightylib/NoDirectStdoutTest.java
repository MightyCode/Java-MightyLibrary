package io.github.mightycode.mightylib;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Guard of the rule "information goes through Logger.Info / Logger.Debug" (docs/bonnes-pratiques.md): no direct
 * System.out write in the sources of mightylib and of its test kit, so that the thresholds, the log file and the
 * console see every message. A dump returns its text (a debug message gives it to Logger). Read from the sources
 * (working directory of the tests = folder of the module).
 */
class NoDirectStdoutTest {
    static final Pattern FORBIDDEN = Pattern.compile("System\\.out\\.(?:print|write|format)");

    private static final Path LIBRARY = Paths.get("src/main/java");
    private static final Path KIT = Paths.get("../mightylib-test/src/main/java");

    // File (relative to the sources) -> why it writes to System.out itself
    private static final Map<String, String> EXCEPTIONS = Map.of();

    @Test
    void libraryAndKitSourcesUseTheLogger() throws IOException {
        List<String> found = new ArrayList<>(NoDirectStderrTest.Find(LIBRARY, FORBIDDEN, EXCEPTIONS));
        found.addAll(NoDirectStderrTest.Find(KIT, FORBIDDEN, EXCEPTIONS));
        assertTrue(found.isEmpty(), "Direct writes to System.out (use Logger.Info / Logger.Debug):\n"
                + String.join("\n", found));
    }

    @Test
    void thePatternFindsTheWrites() {
        assertTrue(FORBIDDEN.matcher("System.out.println(\"--Load batch\");").find());
        assertTrue(FORBIDDEN.matcher("System.out.print(value);").find());
        assertFalse(FORBIDDEN.matcher("System.out.flush();").find());
        assertFalse(FORBIDDEN.matcher("PrintStream old = System.out;").find());
    }

    @Test
    void everyExceptionExistsAndHasAReason() {
        for (Map.Entry<String, String> exception : EXCEPTIONS.entrySet()) {
            assertTrue(Files.isRegularFile(LIBRARY.resolve(exception.getKey())), exception.getKey());
            assertFalse(exception.getValue().trim().isEmpty(), exception.getKey());
        }
    }
}
