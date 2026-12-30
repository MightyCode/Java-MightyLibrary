package io.github.mightycode.mightylibdemo.scenes;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SceneHistoryTest {
    private static final String DIR = SceneHistory.SCENES_DIRECTORY;

    /**
     * A git that never ends. With "starter", it only starts another one on its output, as the git.exe of the PATH of
     * Windows; with "failing", it ends at once with an error; with "recording", it adds its arguments to a file.
     */
    static final class FakeGit {
        public static void main(String[] args) throws Exception {
            if (args[0].equals("starter"))
                new ProcessBuilder(command("git")).inheritIO().start().waitFor();
            else if (args[0].equals("failing"))
                System.exit(1);
            else if (args[0].equals("recording"))
                Files.writeString(Path.of(args[1]),
                        String.join(" ", Arrays.asList(args).subList(2, args.length)) + "\n",
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            else
                Thread.sleep(60_000);
        }

        static List<String> command(String kind) throws URISyntaxException {
            Path classes = Path.of(FakeGit.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-cp",
                    classes.toString(), FakeGit.class.getName(), kind);
        }
    }

    // The process of the reading and its child, once both run
    private static List<ProcessHandle> waitForGit(SceneHistory history) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) {
            Process process = history.process();
            if (process != null) {
                // Windows may give a console process a conhost.exe of its own: only the java one counts
                Optional<ProcessHandle> child = process.descendants()
                        .filter(handle -> handle.info().command().orElse("").contains("java"))
                        .findFirst();
                if (child.isPresent())
                    return List.of(process.toHandle(), child.get());
            }
            // Nothing announces the child of another process
            //noinspection BusyWait
            Thread.sleep(20);
        }
        throw new AssertionError("The process and its child did not start");
    }

    @Test
    void aCancelledReadingDestroysGitAndTheProcessItStarted() throws Exception {
        SceneHistory history = new SceneHistory(FakeGit.command("starter"));
        CompletableFuture<Map<String, SceneHistory.Dates>> reading = CompletableFuture.supplyAsync(history::read);
        List<ProcessHandle> processes = waitForGit(history);

        history.cancel();

        assertNull(reading.get(10, TimeUnit.SECONDS));
        for (ProcessHandle handle : processes)
            handle.onExit().get(10, TimeUnit.SECONDS);
        assertNull(history.process());
    }

    @Test
    void aReadingCancelledBeforeItsStartRunsNothing() throws URISyntaxException {
        SceneHistory history = new SceneHistory(FakeGit.command("git"));
        history.cancel();

        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> assertNull(history.read()));
    }

    @Test
    void aFailingGitGivesNoDates() throws URISyntaxException {
        // Not a missing command: its warning, logged without engine, would reach the engines of the other tests
        assertEquals(Map.of(), new SceneHistory(FakeGit.command("failing")).read());
    }

    @Test
    void gitTakesNoLockThatItsDestructionWouldLeave(@TempDir Path folder) throws Exception {
        Path arguments = folder.resolve("arguments.txt");
        List<String> command = new ArrayList<>(FakeGit.command("recording"));
        command.add(arguments.toString());

        new SceneHistory(command).read();

        List<String> calls = Files.readAllLines(arguments);
        assertEquals(2, calls.size(), calls.toString());
        assertTrue(calls.get(0).startsWith("--no-optional-locks log "), calls.get(0));
        assertTrue(calls.get(1).startsWith("--no-optional-locks status "), calls.get(1));
    }

    @Test
    void addedIsTheFirstCommitAndModifiedTheLast() {
        String log = "@100\n\nA\t" + DIR + "Sprites2D.java\n\n"
                + "@200\n\nA\t" + DIR + "Arcade2D.java\nM\t" + DIR + "Sprites2D.java\n\n"
                + "@300\n\nM\t" + DIR + "Arcade2D.java\n";

        Map<String, SceneHistory.Dates> dates = SceneHistory.ByRelativeName(SceneHistory.ParseLog(log));

        assertEquals(100, dates.get("Sprites2D").added());
        assertEquals(200, dates.get("Sprites2D").modified());
        assertEquals(200, dates.get("Arcade2D").added());
        assertEquals(300, dates.get("Arcade2D").modified());
    }

    @Test
    void aRenameKeepsTheDateOfAddition() {
        String log = "@100\nA\t" + DIR + "Old.java\n"
                + "@200\nR087\t" + DIR + "Old.java\t" + DIR + "Platformer2D/New.java\n";

        Map<String, SceneHistory.Dates> dates = SceneHistory.ByRelativeName(SceneHistory.ParseLog(log));

        assertFalse(dates.containsKey("Old"));
        assertEquals(100, dates.get("Platformer2D.New").added());
        assertEquals(200, dates.get("Platformer2D.New").modified());
    }

    @Test
    void aMoveFromAnOldFolderKeepsTheDateOfAddition() {
        String oldDir = "old/folder/scenes/";
        String log = "@100\nA\t" + oldDir + "Sprites2D.java\n"
                + "@200\nM\t" + oldDir + "Sprites2D.java\n"
                + "@300\nR100\t" + oldDir + "Sprites2D.java\t" + DIR + "Sprites2D.java\n";

        Map<String, SceneHistory.Dates> dates = SceneHistory.ByRelativeName(SceneHistory.ParseLog(log));

        assertEquals(1, dates.size());
        assertEquals(100, dates.get("Sprites2D").added());
        assertEquals(300, dates.get("Sprites2D").modified());
    }

    @Test
    void theStatusOfTheCurrentFolderIsReadAfterAMove() {
        Map<String, SceneHistory.Dates> byPath = SceneHistory.ParseLog(
                "@100\nA\told/scenes/Sprites2D.java\n@200\nR100\told/scenes/Sprites2D.java\t" + DIR + "Sprites2D.java\n");
        SceneHistory.ApplyStatus(byPath, " M " + DIR + "Sprites2D.java\n", path -> 500);

        Map<String, SceneHistory.Dates> dates = SceneHistory.ByRelativeName(byPath);

        assertEquals(100, dates.get("Sprites2D").added());
        assertEquals(500, dates.get("Sprites2D").modified());
    }

    @Test
    void aDeletedSceneHasNoDates() {
        String log = "@100\nA\t" + DIR + "Gone.java\n@200\nD\t" + DIR + "Gone.java\n";

        assertTrue(SceneHistory.ParseLog(log).isEmpty());
    }

    @Test
    void changesNotCommittedTakeTheDateOfTheFile() {
        Map<String, SceneHistory.Dates> byPath = SceneHistory.ParseLog("@100\nA\t" + DIR + "Sprites2D.java\n");
        String status = " M " + DIR + "Sprites2D.java\n?? " + DIR + "NewScene2D.java\n";

        SceneHistory.ApplyStatus(byPath, status, path -> 500);
        Map<String, SceneHistory.Dates> dates = SceneHistory.ByRelativeName(byPath);

        assertEquals(100, dates.get("Sprites2D").added());
        assertEquals(500, dates.get("Sprites2D").modified());
        assertEquals(500, dates.get("NewScene2D").added());
        assertEquals(500, dates.get("NewScene2D").modified());
    }

    @Test
    void onlyTheSourcesOfTheScenesCount() {
        String log = "@100\nA\t" + DIR + "notes.txt\nA\tsrc/Other.java\nA\t" + DIR + "Sprites2D.java\n";

        assertEquals(1, SceneHistory.ByRelativeName(SceneHistory.ParseLog(log)).size());
    }
}
