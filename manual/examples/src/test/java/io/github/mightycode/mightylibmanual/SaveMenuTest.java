package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The menu of the saves, without window: what its lines say, and what each button does to the slots
class SaveMenuTest {
    private TestEngine engine;
    private GameSaves saves;

    @BeforeEach
    void setUp() {
        engine = MightyTest.headless(new EngineConfig()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start();
        saves = engine.engine().saves();
    }

    @AfterEach
    void tearDown() {
        engine.close();
    }

    private void write(String slot, String room, double playTime) {
        engine.supply(() -> {
            GameSave save = saves.create(slot);
            save.summary().setPlayTime(playTime);
            SaveMenu.summarize(save, room);
            return saves.write();
        }).join();
    }

    // What closing the window writes, the player gone further
    private void exit(String room) {
        engine.supply(() -> {
            SaveMenu.summarize(saves.current(), room);
            return saves.writeCopy(SaveMenu.EXIT_SLOT, true);
        }).join();
        engine.run(saves::close);
    }

    private Path file(String slot) {
        return engine.playerDataFolder().resolve("saves").resolve(slot + ".json");
    }

    // Two writes in a row may have the same date, to the millisecond
    private String makeOlder(String slot) throws IOException {
        String content = Files.readString(file(slot));
        String older = content.replaceFirst("\"date\": \"\\d+", "\"date\": \"2000");
        assertNotEquals(content, older);
        Files.writeString(file(slot), older);
        return older;
    }

    private SaveMenu open() {
        SaveMenu menu = engine.supply(() -> new SaveMenu(saves));
        waitFor(menu);
        return menu;
    }

    // A menu without save has nothing to continue: its lines are then complete too
    private void waitFor(SaveMenu menu) {
        engine.loadUntilDone();
        long end = System.nanoTime() + 10_000_000_000L;
        while (menu.isReading()) {
            assertTrue(System.nanoTime() < end, "the slots are never read");
            engine.ticks(1);
        }
    }

    @Test
    void theLinesOfTheMenu() throws IOException {
        write("slot1", "Cave", 3720);
        write("slot2", "Tower", 0);
        Path folder = engine.playerDataFolder().resolve("saves");
        Files.writeString(folder.resolve("slot3.json"), "{");
        Files.writeString(folder.resolve("slot4.json"), "{\"format\": 2}");
        exit("Sky");

        List<String> lines = open().lines();
        assertEquals(4, lines.size(), lines::toString);
        assertTrue(lines.get(0).matches("slot1: Cave, \\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d, 1:02"), lines.get(0));
        assertTrue(lines.get(1).startsWith("slot2: Tower, "), lines.get(1));
        assertEquals("slot3: damaged", lines.get(2));
        assertEquals("slot4: unknown (update the game to play it)", lines.get(3));
    }

    @Test
    void continueGoesOnWithTheSaveOfTheExitInTheSlotOfThePlayer() throws IOException {
        assertFalse(open().canContinue());
        write("slot1", "Cave", 10);
        exit("Tower");
        makeOlder("slot1");

        SaveMenu menu = open();
        assertTrue(menu.canContinue());
        assertTrue(engine.supply(() -> continued(menu)));
        assertEquals("slot1", saves.currentSlot());
        assertEquals("Tower", saves.current().summary().values(SaveMenu.GAME).getString("room", ""));
    }

    // A copy the player made is another line of the menu: it goes on where it is
    @Test
    void aCopyIsPlayedInItsOwnSlot() throws IOException {
        write("slot1", "Cave", 10);
        engine.supply(() -> saves.writeCopy("slot2", false)).join();
        engine.run(saves::close);
        makeOlder("slot1");
        SaveMenu menu = open();
        assertTrue(engine.supply(() -> continued(menu)));
        assertEquals("slot2", saves.currentSlot());
    }

    private static boolean continued(SaveMenu menu) {
        try {
            return menu.continueLatest();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void anotherGameInTheSlotIsNotWrittenOver() throws IOException {
        write("slot1", "Cave", 10);
        exit("Tower");
        // Deleted by hand, not by the menu, then taken by another game whose date is older
        engine.supply(() -> saves.delete("slot1")).join();
        write("slot1", "Beach", 0);
        engine.run(saves::close);
        String other = makeOlder("slot1");

        SaveMenu menu = open();
        assertTrue(menu.canContinue());
        assertFalse(engine.supply(() -> continued(menu)));
        assertFalse(saves.hasCurrent());
        assertEquals(other, Files.readString(file("slot1")));
    }

    @Test
    void aGameDeletedTakesTheSaveOfItsExitWithIt() throws IOException {
        write("slot2", "Cave", 10);
        exit("Tower");
        SaveMenu menu = open();
        engine.run(() -> {
            try {
                menu.delete("slot2");
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        });
        waitFor(menu);
        assertEquals(List.of(), menu.lines());
        assertFalse(menu.canContinue());
        assertEquals(List.of(), saves.list());
    }

    @Test
    void aNewGameTakesTheFirstFreeSlot() {
        write("slot1", "Cave", 10);
        SaveMenu menu = open();
        assertTrue(engine.supply(() -> menu.newGame(2)).isPresent());
        assertEquals("slot2", saves.currentSlot());
        engine.supply(saves::write).join();
        assertTrue(engine.supply(() -> menu.newGame(2)).isEmpty());
    }

    @Test
    void theExitIsWrittenApart() {
        engine.run(() -> SaveMenu.writeAtTheExit(saves));
        assertTrue(saves.isWriteOnExit());
        assertEquals(SaveMenu.EXIT_SLOT, saves.exitSlot());
    }
}
