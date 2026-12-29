package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The list of the greenhouses without window: sorted, their slots, what can be played, gone on with and deleted
class GreenhouseGamesTest {
    private TestEngine engine;
    private GameSaves saves;
    private PlayerData data;
    private GreenhouseGames games;

    @BeforeEach
    void setUp() {
        engine = MightyTest.headless(new DemoTestConfig().get()).start();
        saves = engine.engine().saves();
        data = engine.engine().playerData();
    }

    @AfterEach
    void tearDown() { engine.close(); }

    private static JSONObject game(String title, String date) {
        GameSave save = new GameSave();
        GreenhouseGame.Name(save, title);
        GreenhouseLevel level = GreenhouseGame.Open(save, SeedCatalog.OfTheGame(), new SeededRandom(3));
        level.start(60);
        GreenhouseGame.Keep(save, level);
        save.summary().setDate(date == null ? null : Instant.parse(date)).setPlayTime(3720);
        return WrittenGame.Json(save);
    }

    private void put(String slot, String content) { data.write("saves/" + slot + ".json", content).join(); }

    private void put(String slot, String title, String date) { put(slot, game(title, date).toString()); }

    private static String ofVersion(JSONObject save, String namespace, int version) {
        JSONObject sections = save.getJSONObject("sections");
        if (!sections.has(namespace))
            sections.put(namespace, new JSONObject().put("values", new JSONObject()).put("objects", new JSONObject()));
        sections.getJSONObject(namespace).put("version", version);
        return save.toString();
    }

    private void open() {
        games = engine.supply(() -> new GreenhouseGames(saves));
        readAll();
    }

    // The workers fill the list
    private void readAll() {
        long end = System.nanoTime() + 10_000_000_000L;
        while (games.isReading() && System.nanoTime() - end < 0) {
            games.update();
            Thread.onSpinWait();
        }
        assertFalse(games.isReading(), "never read");
    }

    private List<String> slots() {
        return games.lines().stream().map(GreenhouseGames.Line::slot).collect(Collectors.toList());
    }

    private GreenhouseGames.Line line(String slot) {
        return games.lines().stream().filter(line -> line.slot().equals(slot)).findFirst().orElseThrow();
    }

    @Test
    void theLastWrittenIsTheFirst() {
        put("greenhouse-1", "One", "2026-01-02T00:00:00Z");
        put("greenhouse-2", "Two", "2026-01-03T00:00:00Z");
        put("greenhouse-10", "Ten", "2026-01-01T00:00:00Z");
        put("greenhouse-3", "Undated", null);
        put("greenhouse-4", "{");
        // Of another scene, written since
        put("java-platformer", "Not a greenhouse", "2026-02-01T00:00:00Z");
        open();
        assertEquals(List.of("greenhouse-2", "greenhouse-1", "greenhouse-10", "greenhouse-4", "greenhouse-3"), slots());
        assertTrue(line("greenhouse-1").text().startsWith("One, season 1, 20 coins, 2026-01-0"),
                line("greenhouse-1").text());
        assertTrue(line("greenhouse-1").details().contains("Played 1:02"), line("greenhouse-1").details());
        assertTrue(games.canContinue());
        assertEquals("greenhouse-2", games.latest());
        assertFalse(games.update(), "nothing changed");
    }

    @Test
    void eachLineSaysWhyItCannotBePlayed() {
        put("greenhouse-1", "One", "2026-01-02T00:00:00Z");
        put("greenhouse-2", "{");
        put("greenhouse-3", ofVersion(game("Later", "2026-02-01T00:00:00Z"), "greenhouse", GreenhouseGame.VERSION + 1));
        put("greenhouse-4", ofVersion(game("Later mod", "2026-02-02T00:00:00Z"), "demo", 99));
        put("greenhouse-5", "{\"format\": 2}");
        JSONObject modded = game("Modded", "2026-01-01T12:00:00Z");
        ofVersion(modded, "some_mod", 1);
        modded.getJSONObject("sections").getJSONObject("some_mod").getJSONObject("values").put("n", 1);
        put("greenhouse-7", modded.toString());
        data.write("saves/greenhouse-6.json.bak", game("Copy", "2026-01-01T00:00:00Z").toString()).join();
        data.write("saves/greenhouse-8.json.bak", modded.toString()).join();
        engine.expectProblem(ELogLevel.WARNING, "greenhouse-");
        open();
        assertTrue(line("greenhouse-1").isPlayable());
        assertEquals("", line("greenhouse-1").problem());
        assertFalse(line("greenhouse-2").isPlayable());
        assertEquals("greenhouse-2  (damaged)", line("greenhouse-2").text());
        assertFalse(line("greenhouse-3").isPlayable());
        assertTrue(line("greenhouse-3").text().startsWith("Later, season 1"), "its summary is there");
        assertTrue(line("greenhouse-3").text().endsWith("(update the game to play it)"));
        assertEquals("update demo to play it", line("greenhouse-4").problem());
        assertFalse(line("greenhouse-5").isPlayable());
        assertTrue(line("greenhouse-6").isPlayable());
        assertEquals("an earlier write", line("greenhouse-6").problem());
        assertEquals("an earlier write, without some_mod", line("greenhouse-8").problem());
        assertTrue(line("greenhouse-7").isPlayable());
        assertTrue(line("greenhouse-7").text().endsWith("(without some_mod)"), line("greenhouse-7").text());
        assertEquals(List.of("some_mod"), line("greenhouse-7").missingPlugins());
        assertEquals("greenhouse-1", games.latest(), "those too recent are not gone on with");
    }

    @Test
    void aNewGameNeverTakesTheSlotOfADeletedOne() {
        open();
        assertTrue(games.canCreate());
        assertFalse(games.canContinue());
        assertEquals("Greenhouse 1", games.proposedTitle());
        put("greenhouse-1", "One", "2026-01-01T00:00:00Z");
        put("greenhouse-7", "Seven", "2026-01-02T00:00:00Z");
        put("greenhouse-mine", "By hand", "2026-01-03T00:00:00Z");
        open();
        assertEquals(3, games.lines().size());
        engine.supply(() -> games.delete("greenhouse-7")).join();
        assertEquals(List.of("greenhouse-mine", "greenhouse-1"), slots(), "at once");
        readAll();
        assertEquals("Greenhouse 8", games.proposedTitle());
        engine.run(() -> games.create("  My house  "));
        assertEquals("greenhouse-8", saves.currentSlot());
        assertEquals("My house", GreenhouseGame.Title(saves.current()));
        assertTrue(GreenhouseGame.IsOne(saves.current()));
        assertFalse(saves.exists("greenhouse-8"), "not written yet");
    }

    @Test
    void theNameIsTheOneProposedOrIsCut() {
        open();
        engine.run(() -> games.create("   "));
        assertEquals("Greenhouse 1", GreenhouseGame.Title(saves.current()));
        engine.run(() -> games.create("x".repeat(GreenhouseGames.MAX_TITLE + 5)));
        assertEquals("greenhouse-2", saves.currentSlot());
        assertEquals("x".repeat(GreenhouseGames.MAX_TITLE), GreenhouseGame.Title(saves.current()));
    }

    @Test
    void aGameDeletedIsNotGoneOnWith() {
        put("greenhouse-1", "One", "2026-01-01T00:00:00Z");
        put("greenhouse-2", "Two", "2026-01-02T00:00:00Z");
        open();
        engine.supply(() -> games.delete("greenhouse-2")).join();
        assertFalse(games.canContinue(), "read again");
        assertTrue(line("greenhouse-1").text().startsWith("One, season"), "as it was read before");
        readAll();
        assertEquals("greenhouse-1", games.latest());
        assertFalse(saves.exists("greenhouse-2"));
    }

    // Nothing can be gone on with until the folder is read again
    @Test
    void aGameTheDiskRefusesToDeleteComesBack() throws IOException {
        put("greenhouse-1", "One", "2026-01-01T00:00:00Z");
        put("greenhouse-2", "Two", "2026-01-02T00:00:00Z");
        // Not empty, in the place of the copy: the system refuses to delete it
        Files.createDirectories(data.folder().resolve("saves").resolve("greenhouse-2.json.bak").resolve("inside"));
        open();
        CompletableFuture<Void> deleted = engine.supply(() -> games.delete("greenhouse-2"));
        assertEquals(List.of("greenhouse-1"), slots());
        assertThrows(CompletionException.class, deleted::join);
        assertTrue(games.update(), "what can be done changed");
        assertTrue(games.isReading());
        assertFalse(games.canContinue());
        readAll();
        assertEquals(List.of("greenhouse-2", "greenhouse-1"), slots());
        assertEquals("greenhouse-2", games.latest());
    }

    @Test
    void aGameIsPlayed() throws IOException {
        put("greenhouse-1", "One", "2026-01-01T00:00:00Z");
        open();
        assertTrue(engine.supply(() -> {
            try {
                return games.play("greenhouse-1");
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        }).hasSave());
        assertEquals("greenhouse-1", saves.currentSlot());
        assertEquals(1, GreenhouseGame.Open(saves.current(), SeedCatalog.OfTheGame(), new SeededRandom(1)).season());
    }
}
