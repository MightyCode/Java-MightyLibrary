package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.ProjectVersion;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/*
 * Bench of GameSaves.write as the main thread sees it (the disk is not in it): 1 000, 5 000 and 20 000 states, and an
 * object of 600 beds. Only with -Dmightylib.bench=true: it measures, it checks nothing. One JSON line per case: ms of
 * the first write (a cold JVM only for a method run alone), median of the next ones, its parts (tree of the JSON,
 * text, text read again to check it), and KiB of the file. Indicative bound: 5 000 states under 16 ms, a frame.
 */
@EnabledIfSystemProperty(named = "mightylib.bench", matches = "true")
class SaveWriteBenchTest {
    private static final int WARM_UP = 60, PASSES = 41;

    // The beds of a game of management: what each one holds, and since when
    private static final class Beds {
        private static final SavedObject<Beds> SAVED = SavedObject.of("game:beds", Beds::new, json -> new Beds(),
                Beds::toJson);

        private final float[] ages = new float[600];

        private JSONObject toJson() {
            JSONArray beds = new JSONArray();
            for (int bed = 0; bed < ages.length; ++bed)
                beds.put(new JSONObject().put("bed", bed).put("seed", "game:lettuce").put("age", ages[bed] + bed * 0.37));
            return new JSONObject().put("beds", beds);
        }
    }

    @TempDir
    Path folder;

    private static double millis(Runnable action) {
        long start = System.nanoTime();
        action.run();
        return (System.nanoTime() - start) / 1e6;
    }

    private static double median(Supplier<Double> measure) {
        double[] values = new double[PASSES];
        for (int pass = 0; pass < PASSES; ++pass)
            values[pass] = measure.get();
        Arrays.sort(values);
        return values[PASSES / 2];
    }

    private void bench(String name, Consumer<GameSave> filling) {
        SaveDeclaration game = new SaveDeclaration("game", 1, List.of(Beds.SAVED), Map.of());
        GameSaves saves = new GameSaves(new PlayerData(folder), List.of(game), ProjectVersion.unknown(), Runnable::run,
                save -> {});
        GameSave save = saves.create("slot");
        save.section("game").values().setInt("coins", 12);
        filling.accept(save);

        // Each one on the disk before the next: a game does not write twice in a frame
        Supplier<Double> write = () -> {
            long start = System.nanoTime();
            var asked = saves.write();
            double time = (System.nanoTime() - start) / 1e6;
            asked.join();
            return time;
        };
        double first = write.get();
        for (int i = 0; i < WARM_UP; ++i)
            write.get();
        double whole = median(write);

        JSONObject[] tree = new JSONObject[1];
        String[] text = new String[1];
        double treeTime = median(() -> millis(() -> tree[0] = save.toJson()));
        double textTime = median(() -> millis(() -> text[0] = tree[0].toString(2)));
        double readingTime = median(() -> millis(() -> new JSONObject(text[0])));
        System.out.printf(Locale.ROOT, "{\"bench\": \"%s\", \"firstMs\": %.1f, \"writeMs\": %.2f, \"treeMs\": %.2f, "
                + "\"textMs\": %.2f, \"readingMs\": %.2f, \"fileKiB\": %d}%n", name, first, whole, treeTime, textTime,
                readingTime, text[0].getBytes(StandardCharsets.UTF_8).length / 1024);
    }

    private void states(int count) {
        bench("write " + count + " states", save -> {
            for (int i = 0; i < count; ++i)
                save.states().of(new EntityId("map" + i / 100, i)).setBool("opened", true).setInt("hits", i)
                        .setFloat("x", i * 1.5f).setString("item", "key" + i);
        });
    }

    @Test
    void states1000() { states(1000); }

    @Test
    void states5000() { states(5000); }

    @Test
    void states20000() { states(20000); }

    @Test
    void anObjectOf600Beds() { bench("write an object of 600 beds", save -> save.get(Beds.SAVED)); }
}
