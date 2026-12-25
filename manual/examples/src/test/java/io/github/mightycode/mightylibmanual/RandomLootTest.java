package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

// The example of the page about the random draws: the chests replayed from a seed, from a save, whatever the effects
class RandomLootTest {
    private static List<String> open(RandomLoot loot, int chests) {
        List<String> opened = new ArrayList<>();
        for (int i = 0; i < chests; ++i)
            opened.add(loot.open());
        return opened;
    }

    // @start region=test
    @Test
    void theSameSeedGivesTheSameChests() {
        try (TestEngine engine = MightyTest.headless(new ManualTestConfig().get()).start()) {
            RandomLoot loot = new RandomLoot(engine.engine());
            loot.newRun(42);
            List<String> first = open(loot, 20);

            loot.newRun(42);
            // What is only seen draws elsewhere: the chests stay the same
            engine.engine().random().effects().nextFloat();
            assertEquals(first, open(loot, 20));
        }
    }
    // @end

    @Test
    void aSaveGoesOnWhereTheDrawsWere() throws Exception {
        try (TestEngine engine = MightyTest.headless(new ManualTestConfig().get()).start()) {
            RandomLoot loot = new RandomLoot(engine.engine());
            loot.newRun(42);
            List<String> start = open(loot, 20);
            // As written in a file
            String save = loot.save().toString();
            List<String> next = open(loot, 20);
            assertNotEquals(start, next);

            loot.newRun(7);
            loot.load(new JSONObject(save));
            assertEquals(42, engine.engine().random().seed());
            assertEquals(next, open(loot, 20));

            loot.load(new JSONObject(save));
            int coins = loot.countDungeon(engine.engine(), 100).get(10, TimeUnit.SECONDS);
            loot.load(new JSONObject(save));
            assertEquals(coins, loot.countDungeon(engine.engine(), 100).get(10, TimeUnit.SECONDS));
        }
    }
}
