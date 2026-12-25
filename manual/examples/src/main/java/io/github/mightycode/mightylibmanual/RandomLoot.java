package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.random.RandomStreams;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.registry.Identifier;
import org.json.JSONObject;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * The loot of the chests of a game: drawn in a stream of its own, replayed from the seed of the run, saved in the
 * middle of its draws.
 */
public class RandomLoot {
    // @start region=stream
    private static final Identifier LOOT = Identifier.of("mygame", "loot");
    private static final List<String> TREASURES = List.of("a key", "a potion", "a map");

    private final RandomStreams random;
    private final SeededRandom loot;

    public RandomLoot(Engine engine) {
        random = engine.random();
        // Always the same object for this name: kept in a field
        loot = random.stream(LOOT);
    }
    // @end

    // @start region=draw
    /** What a chest holds. */
    public String open() {
        // One chest out of four holds a treasure, the others from 5 to 20 coins
        if (loot.chance(0.25f))
            return loot.pick(TREASURES);
        return loot.range(5, 20) + " coins";
    }
    // @end

    // @start region=seed
    /** A new run: the same seed gives the same chests. */
    public void newRun(long seed) {
        random.setSeed(seed);
    }
    // @end

    // @start region=save
    /** What a save keeps: the seed of the run, and where each stream is in its draws. */
    public JSONObject save() {
        JSONObject states = new JSONObject();
        for (Map.Entry<Identifier, SeededRandom> stream : random.streams().entrySet())
            states.put(stream.getKey().toString(), stream.getValue().state());
        return new JSONObject().put("seed", random.seed()).put("states", states);
    }

    public void load(JSONObject save) {
        // First the seed, which puts every stream back at its start, then the states
        random.setSeed(save.getLong("seed"));
        JSONObject states = save.getJSONObject("states");
        for (String name : states.keySet())
            random.stream(Identifier.parse(name)).setState(states.getLong(name));
    }
    // @end

    // @start region=worker
    /** The coins of a whole dungeon, counted by a worker. */
    public CompletableFuture<Integer> countDungeon(Engine engine, int chests) {
        // Here, on the main thread: the generator of the task has its own draws
        SeededRandom dungeon = loot.fork();
        CompletableFuture<Integer> total = new CompletableFuture<>();
        engine.workers().execute(() -> {
            int coins = 0;
            for (int i = 0; i < chests; ++i)
                coins += dungeon.range(5, 20);
            total.complete(coins);
        });
        return total;
    }
    // @end
}
