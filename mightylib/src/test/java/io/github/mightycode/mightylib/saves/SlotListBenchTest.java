package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.ProjectVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/*
 * Bench of the list of the slots of a menu: 300 saves of 100 states, 100 saves of 5 000 states, on two workers.
 * Only with -Dmightylib.bench=true: it measures, it checks nothing. One JSON line per case: ms of the first list (a
 * cold JVM, as the menu of a game just started), ms of a list and of one slot once warm (medians), and KiB of a file.
 * Indicative bound: a list under 2 s.
 */
@EnabledIfSystemProperty(named = "mightylib.bench", matches = "true")
class SlotListBenchTest {
    private static final int PASSES = 7;

    @TempDir
    Path folder;

    private static String save(int states) {
        GameSave save = new GameSave();
        for (int i = 0; i < states; ++i)
            save.states().of(new EntityId("map" + i / 100, i)).setBool("opened", true).setInt("hits", i)
                    .setFloat("x", i * 1.5f).setString("item", "key" + i);
        save.section("game").values().setInt("coins", 12);
        save.summary().setDate(Instant.parse("2026-12-29T15:04:05Z")).setPlayTime(1234.5);
        save.summary().values("game").setString("room", "Cave");
        return save.toJson().toString(2);
    }

    private static double list(GameSaves saves) throws InterruptedException {
        long start = System.nanoTime();
        SlotList list = saves.readList();
        while (!list.isDone())
            Thread.sleep(1);
        return (System.nanoTime() - start) / 1e6;
    }

    private static double median(double[] values) {
        Arrays.sort(values);
        return values[values.length / 2];
    }

    private void bench(String name, int slots, int states) throws IOException, InterruptedException {
        Path player = folder.resolve(name);
        Files.createDirectories(player.resolve("saves"));
        byte[] content = save(states).getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < slots; ++i)
            Files.write(player.resolve("saves/slot" + i + ".json"), content);

        ExecutorService workers = Executors.newFixedThreadPool(4);
        try {
            GameSaves saves = new GameSaves(new PlayerData(player), List.of(), ProjectVersion.unknown(), workers,
                    save -> {});
            double first = list(saves);
            double[] lists = new double[PASSES];
            double[] ones = new double[PASSES];
            for (int pass = 0; pass < PASSES; ++pass) {
                lists[pass] = list(saves);
                long start = System.nanoTime();
                saves.readSummary("slot0");
                ones[pass] = (System.nanoTime() - start) / 1e6;
            }
            System.out.printf(Locale.ROOT, "{\"bench\": \"%s\", \"firstListMs\": %.0f, \"listMs\": %.0f, "
                    + "\"slotMs\": %.2f, \"fileKiB\": %d}%n", name, first, median(lists), median(ones),
                    content.length / 1024);
        } finally {
            workers.shutdownNow();
        }
    }

    // The two cases in one JVM: the first one is the cold one
    @Test
    void lists() throws IOException, InterruptedException {
        bench("slots 300 x 100 states", 300, 100);
        bench("slots 100 x 5000 states", 100, 5000);
    }
}
