package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

// The rules of Greenhouse2D without window: the beds, the stock, the orders and the end of the season
class GreenhouseLevelTest {
    private static final float TICK = 1 / 70f;

    // The orders a test chooses: this seed and count, the same draw for the rest (bonus, end, next one)
    private static final class FixedOrders extends Random {
        private static final long serialVersionUID = 1;
        private int seed = ESeed.LETTUCE.ordinal(), count = 1;
        private float rest;
        private boolean countNext;
        // They last as long as they can, whatever the rest is
        private boolean longOrders;
        private int floats;

        @Override
        public int nextInt(int bound) {
            countNext = !countNext;
            return countNext ? seed : count - 1;
        }

        @Override
        public float nextFloat() { return ++floats % 3 == 2 && longOrders ? 0.99f : rest; }

        private int orders() { return floats / 3; }
    }

    private final FixedOrders draws = new FixedOrders();
    private GreenhouseLevel level;

    @BeforeEach
    void setUp() {
        level = new GreenhouseLevel(draws);
        level.start(180);
    }

    private void pass(float seconds) {
        for (int i = Math.round(seconds / TICK); i > 0; --i)
            level.update(TICK);
    }

    // Harvested at once: a crop of this seed, each from its own bed
    private void grow(ESeed seed, int count) {
        level.hold(seed);
        for (int bed = 0; bed < count; ++bed)
            assertEquals(EBedAct.PLANTED, level.act(bed));
        pass(seed.growth() + 0.1f);
        for (int bed = 0; bed < count; ++bed)
            assertEquals(EBedAct.HARVESTED, level.act(bed));
    }

    @Test
    void aBedGoesFromTheSeedToTheHarvest() {
        assertEquals(EBedState.EMPTY, level.state(7));
        assertNull(level.planted(7));
        assertEquals(EBedAct.PLANTED, level.act(7));
        assertEquals(EBedState.GROWING, level.state(7));
        assertEquals(ESeed.LETTUCE, level.planted(7));
        assertEquals(GreenhouseLevel.START_COINS - ESeed.LETTUCE.price(), level.coins());
        assertEquals(EBedAct.NOTHING, level.act(7), "it grows");

        pass(4);
        assertEquals(0.5f, level.progress(7), 0.01f);
        assertEquals(4, level.secondsLeft(7), 0.05f);
        int version = level.version();
        pass(3.9f);
        assertEquals(EBedState.GROWING, level.state(7));
        assertEquals(version + 1, level.version(), "the first order only");
        pass(0.2f);
        assertEquals(EBedState.RIPE, level.state(7));
        assertEquals(version + 2, level.version());
        assertEquals(1, level.progress(7));
        assertEquals(ESeed.LETTUCE.ripeness(), level.secondsLeft(7), 0.2f);

        assertEquals(EBedAct.HARVESTED, level.act(7));
        assertEquals(EBedState.EMPTY, level.state(7));
        assertEquals(1, level.stock(ESeed.LETTUCE));
        assertEquals(0, level.stock(ESeed.CARROT));
        assertEquals(EBedState.EMPTY, level.state(8), "each bed its own");
    }

    @Test
    void whatIsNotHarvestedWithers() {
        level.act(0);
        pass(ESeed.LETTUCE.growth() + ESeed.LETTUCE.ripeness() - 0.1f);
        assertEquals(EBedState.RIPE, level.state(0));
        int version = level.version();
        pass(0.2f);
        assertEquals(EBedState.WITHERED, level.state(0));
        assertNotEquals(version, level.version());
        assertEquals(0, level.secondsLeft(0));
        assertEquals(EBedAct.CLEARED, level.act(0));
        assertEquals(EBedState.EMPTY, level.state(0));
        assertEquals(0, level.stock(ESeed.LETTUCE), "lost");
    }

    @Test
    void aSeedIsPaid() {
        level.hold(ESeed.PUMPKIN);
        assertEquals(EBedAct.PLANTED, level.act(0));
        assertEquals(5, level.coins());
        int version = level.version();
        assertEquals(EBedAct.TOO_POOR, level.act(1));
        assertEquals(5, level.coins());
        assertEquals(EBedState.EMPTY, level.state(1));
        assertEquals(version, level.version());
        level.hold(ESeed.CARROT);
        assertEquals(EBedAct.PLANTED, level.act(1));
        assertEquals(ESeed.PUMPKIN, level.planted(0), "the seed in hand is for the next ones");
    }

    @Test
    void anOrderIsDelivered() {
        draws.count = 2;
        pass(GreenhouseLevel.FIRST_ORDER + 0.1f);
        assertEquals(1, level.orders().size());
        assertEquals(1, level.arrived());
        Order order = level.orders().get(0);
        assertEquals(2, order.count());
        assertEquals(2, order.bonus(), "a quarter of 2 x 4");
        assertEquals(10, order.pays());
        assertFalse(level.deliver(order), "nothing in stock");

        level.act(0);
        level.act(1);
        pass(ESeed.LETTUCE.growth() + 0.1f);
        level.act(0);
        assertFalse(level.canDeliver(order), "one of two");
        level.act(1);
        int coins = level.coins();
        assertTrue(level.deliver(order));
        assertEquals(coins + 10, level.coins());
        assertEquals(0, level.stock(ESeed.LETTUCE));
        assertEquals(1, level.delivered());
        assertFalse(level.orders().contains(order));
        assertFalse(level.deliver(order), "once");
    }

    @Test
    void anOrderEnds() {
        grow(ESeed.LETTUCE, 1);
        Order order = level.orders().get(0);
        assertTrue(level.canDeliver(order));
        pass(level.secondsLeft(order) - 0.1f);
        assertTrue(level.orders().contains(order));
        int version = level.version();
        pass(0.2f);
        assertFalse(level.orders().contains(order));
        assertNotEquals(version, level.version());
        assertFalse(level.deliver(order));
        assertEquals(1, level.stock(ESeed.LETTUCE));
    }

    // One every 10 seconds, that lasts almost 70: from the fifth to the seventh, turned away
    @Test
    void onlySomeOrdersWaitTogether() {
        draws.longOrders = true;
        pass(GreenhouseLevel.FIRST_ORDER + 65);
        assertEquals(GreenhouseLevel.MAX_ORDERS, level.orders().size());
        assertEquals(GreenhouseLevel.MAX_ORDERS, level.arrived());
        assertEquals(7, draws.orders(), "drawn all the same");
        // The first one ends just before the eighth comes
        pass(6);
        assertEquals(GreenhouseLevel.MAX_ORDERS, level.orders().size());
        assertEquals(GreenhouseLevel.MAX_ORDERS + 1, level.arrived());
        assertThrows(UnsupportedOperationException.class, () -> level.orders().clear());
    }

    @Test
    void twoOrdersShareTheStock() {
        grow(ESeed.LETTUCE, 1);
        pass(7);
        List<Order> two = List.copyOf(level.orders());
        assertEquals(2, two.size());
        assertTrue(level.canDeliver(two.get(0)));
        assertTrue(level.canDeliver(two.get(1)));
        assertTrue(level.deliver(two.get(1)));
        assertFalse(level.canDeliver(two.get(0)));
        assertEquals(List.of(two.get(0)), level.orders());
    }

    @Test
    void theRestIsSoldAtTheBasePrice() {
        grow(ESeed.LETTUCE, 3);
        int coins = level.coins();
        assertEquals(12, level.stockValue());
        assertEquals(12, level.sellStock());
        assertEquals(coins + 12, level.coins());
        assertEquals(0, level.stock(ESeed.LETTUCE));
        int version = level.version();
        assertEquals(0, level.sellStock());
        assertEquals(version, level.version());
    }

    @Test
    void theSeasonEndsAndSellsTheStock() {
        level.start(60);
        grow(ESeed.LETTUCE, 2);
        level.act(5);
        int coins = level.coins();
        pass(60);
        assertEquals(EGreenhousePhase.RESULT, level.phase());
        assertEquals(0, level.secondsLeft());
        assertEquals(coins + 8, level.coins());
        assertFalse(level.isGoalReached());

        String trace = level.trace();
        assertEquals(EBedAct.NOTHING, level.act(5));
        assertEquals(EBedAct.NOTHING, level.act(6));
        for (Order order : level.orders())
            assertFalse(level.deliver(order));
        pass(10);
        assertEquals(trace, level.trace());

        level.start(180);
        assertEquals(EGreenhousePhase.SEASON, level.phase());
        assertEquals(GreenhouseLevel.START_COINS, level.coins());
        assertEquals(GreenhouseLevel.BEDS, level.count(EBedState.EMPTY));
        assertEquals(List.of(), level.orders());
    }

    @Test
    void theGoalCanBeReached() {
        for (int round = 0; round < 8 && !level.isGoalReached(); ++round) {
            grow(ESeed.LETTUCE, Math.min(40, level.coins() / ESeed.LETTUCE.price()));
            level.sellStock();
        }
        assertEquals(EGreenhousePhase.SEASON, level.phase());
        assertTrue(level.isGoalReached(), level.trace());
    }

    // What a player does every second, whatever it is
    private static String play(long seed) {
        GreenhouseLevel played = new GreenhouseLevel(new Random(seed));
        played.start(60);
        for (int second = 0; second < 60; ++second) {
            played.hold(ESeed.values()[second % 3]);
            for (int bed = 0; bed < 4; ++bed)
                played.act(second * 7 % 11 + bed);
            for (Order order : List.copyOf(played.orders()))
                played.deliver(order);
            for (int tick = 0; tick < 70; ++tick)
                played.update(TICK);
        }
        return played.trace() + " " + played.arrived() + " " + played.delivered();
    }

    @Test
    void theSameDrawsGiveTheSameGame() {
        assertEquals(play(5), play(5));
        assertNotEquals(play(5), play(6));
    }

    // Whether the orders that come find a place or not
    @Test
    void theOrdersDoNotDependOnThePlayer() {
        GreenhouseLevel idle = new GreenhouseLevel(new Random(9));
        GreenhouseLevel busy = new GreenhouseLevel(new Random(9));
        idle.start(180);
        busy.start(180);
        for (int bed = 0; bed < 10; ++bed)
            busy.act(bed);
        for (int i = 0; i < 9 * 70; ++i) {
            idle.update(TICK);
            busy.update(TICK);
        }
        assertEquals(idle.orders().toString(), busy.orders().toString());
    }

    @Test
    void nothingMovesWhenTheTimeDoesNot() {
        level.act(3);
        pass(9);
        String trace = level.trace();
        int version = level.version();
        for (int i = 0; i < 100; ++i)
            level.update(0);
        assertEquals(trace, level.trace());
        assertEquals(version, level.version());
    }
}
