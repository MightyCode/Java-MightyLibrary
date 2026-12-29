package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.random.SeededRandom;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/**
 * The rules of Greenhouse2D without GL: {@link #BEDS} beds to plant, to harvest before they wither, and orders to fill
 * before their end, during a season. The time and the draws are given by the caller: the same ones give the same game.
 *
 * <p>A bed keeps the time it was planted at, and its state is worked out when it is read: a tick does not go through the
 * beds, but at the moment one of them changes ({@link #version}).
 */
public final class GreenhouseLevel {
    public static final int BEDS = 600;
    public static final int START_COINS = 20, GOAL = 200, MAX_ORDERS = 4;
    /** Seconds before the first order: the player looks around. */
    static final float FIRST_ORDER = 5;
    // Seconds between two orders, and what an order gives: from, to
    private static final float ORDER_EVERY_FROM = 10, ORDER_EVERY_TO = 20;
    private static final float ORDER_LASTS_FROM = 40, ORDER_LASTS_TO = 70;
    private static final int ORDER_COUNT = 4;
    // Of the sale of what the order takes
    private static final float BONUS_FROM = 0.25f, BONUS_TO = 0.75f;

    private final Random random;
    // The same generator, whose state is kept; null for the draws of a test
    private final SeededRandom savedRandom;
    // Null for an empty bed
    private final Seed[] planted = new Seed[BEDS];
    // The time it was planted at
    private final double[] plantedAt = new double[BEDS];
    private final SeedCatalog catalog;
    private final GreenhouseStock stock;
    private final List<Order> orders = new ArrayList<>();
    private final List<Order> ordersView = Collections.unmodifiableList(orders);

    private float seconds;
    private double time, nextOrder;
    // The first time a bed changes by itself; infinite when none does
    private double nextChange;
    private int season, coins, arrived, delivered, version;
    private Seed hand;

    /**
     * Starts nothing: see {@link #start} and {@link #restore}.
     *
     * @param random  the draws, that nothing else uses if the game is to be the same once restored
     * @param catalog the seeds planted and ordered; it must not change any more
     * @param stock   changed by the rules, and by nothing else
     */
    public GreenhouseLevel(SeededRandom random, SeedCatalog catalog, GreenhouseStock stock) {
        this(random, random, catalog, stock);
    }

    // Draws chosen by a test: no state to take
    GreenhouseLevel(Random random) { this(random, null, SeedCatalog.OfTheGame(), new GreenhouseStock()); }

    private GreenhouseLevel(Random random, SeededRandom savedRandom, SeedCatalog catalog, GreenhouseStock stock) {
        this.random = Objects.requireNonNull(random, "random");
        this.savedRandom = savedRandom;
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        hand = catalog.seeds().get(0);
        this.stock = Objects.requireNonNull(stock, "stock");
    }

    /**
     * The next season, of this many seconds, everything empty but the stock that the season before could not sell, whose
     * mod may be back since. The seed in hand stays.
     */
    public void start(float seconds) {
        // At the end of a season, what is known was sold already
        if (phase() == EGreenhousePhase.SEASON)
            clearStock();
        this.seconds = seconds;
        ++season;
        time = 0;
        nextOrder = FIRST_ORDER;
        nextChange = Double.POSITIVE_INFINITY;
        coins = START_COINS;
        arrived = 0;
        delivered = 0;
        Arrays.fill(planted, null);
        orders.clear();
        ++version;
    }

    /** The season as it is now; the stock, which is not in it, is the one given to the constructor. */
    public GreenhouseState state() {
        if (savedRandom == null)
            throw new IllegalStateException("These draws have no state to keep");
        List<GreenhouseState.Plant> plants = new ArrayList<>();
        for (int bed = 0; bed < BEDS; ++bed) {
            if (planted[bed] != null)
                plants.add(new GreenhouseState.Plant(bed, planted[bed].identifier(), plantedAt[bed]));
        }
        List<GreenhouseState.Waiting> waiting = new ArrayList<>();
        for (Order order : orders)
            waiting.add(new GreenhouseState.Waiting(order.seed().identifier(), order.count(), order.bonus(), order.end()));
        return new GreenhouseState(season, seconds, time, nextOrder, coins, arrived, delivered, hand.identifier(),
                plants, waiting, savedRandom.state());
    }

    /**
     * Goes on with this season, the draws included; the stock stays. What comes from a seed that the catalog does not
     * know keeps its place, but the seed in hand, replaced by the first of the catalog.
     */
    public void restore(GreenhouseState state) {
        if (savedRandom == null)
            throw new IllegalStateException("These draws can't be restored");
        season = state.season;
        seconds = state.seconds;
        time = state.time;
        nextOrder = state.nextOrder;
        coins = state.coins;
        arrived = state.arrived;
        delivered = state.delivered;
        Seed held = catalog.find(state.hand);
        hand = held.isKnown() ? held : catalog.seeds().get(0);
        Arrays.fill(planted, null);
        for (GreenhouseState.Plant plant : state.plants) {
            planted[plant.bed] = catalog.find(plant.seed);
            plantedAt[plant.bed] = plant.at;
        }
        orders.clear();
        for (GreenhouseState.Waiting order : state.orders)
            orders.add(new Order(catalog.find(order.seed), order.count, order.bonus, order.end));
        savedRandom.setState(state.random);
        findNextChange();
        ++version;
    }

    /** The time of the game goes by; at the end of the season, what is left in stock is sold. */
    public void update(float passed) {
        if (phase() == EGreenhousePhase.RESULT || passed <= 0)
            return;

        time = Math.min(time + passed, seconds);
        if (time >= nextChange) {
            ++version;
            findNextChange();
        }
        if (orders.removeIf(order -> order.end() <= time))
            ++version;
        while (time >= nextOrder)
            receiveOrder();
        if (phase() == EGreenhousePhase.RESULT)
            sellStock();
    }

    // Drawn even when it is turned away: the orders of a season do not depend on what the player does
    private void receiveOrder() {
        Seed seed = catalog.seeds().get(random.nextInt(catalog.seeds().size()));
        int count = 1 + random.nextInt(ORDER_COUNT);
        int bonus = Math.round(count * seed.sale() * between(BONUS_FROM, BONUS_TO));
        double end = nextOrder + between(ORDER_LASTS_FROM, ORDER_LASTS_TO);
        nextOrder += between(ORDER_EVERY_FROM, ORDER_EVERY_TO);
        if (orders.size() == MAX_ORDERS)
            return;
        orders.add(new Order(seed, count, bonus, end));
        ++arrived;
        ++version;
    }

    private float between(float from, float to) { return from + (to - from) * random.nextFloat(); }

    private void findNextChange() {
        nextChange = Double.POSITIVE_INFINITY;
        for (int bed = 0; bed < BEDS; ++bed)
            nextChange = Math.min(nextChange, changesAt(bed));
    }

    // Infinite for a bed that waits for the player
    private double changesAt(int bed) {
        EBedState state = state(bed);
        if (state == EBedState.GROWING)
            return plantedAt[bed] + planted[bed].growth();
        if (state == EBedState.RIPE)
            return plantedAt[bed] + planted[bed].growth() + planted[bed].ripeness();
        return Double.POSITIVE_INFINITY;
    }

    // ---- The player ----

    /** The obvious action on this bed: plants the seed in hand, harvests, or clears what withered or is not known. */
    public EBedAct act(int bed) {
        EBedState state = state(bed);
        if (phase() == EGreenhousePhase.RESULT || state == EBedState.GROWING)
            return EBedAct.NOTHING;
        if (state == EBedState.EMPTY) {
            if (coins < hand.price())
                return EBedAct.TOO_POOR;
            coins -= hand.price();
            planted[bed] = hand;
            plantedAt[bed] = time;
            nextChange = Math.min(nextChange, changesAt(bed));
            ++version;
            return EBedAct.PLANTED;
        }

        Seed taken = planted[bed];
        planted[bed] = null;
        if (state == EBedState.RIPE) {
            stock.add(taken, 1);
            catalog.harvested(taken);
        }
        ++version;
        return state == EBedState.RIPE ? EBedAct.HARVESTED : EBedAct.CLEARED;
    }

    /** The seed the next beds are planted with. */
    public void hold(Seed seed) {
        if (hand != Objects.requireNonNull(seed, "seed"))
            ++version;
        hand = seed;
    }

    /** Whether the order still waits, and the stock holds what it asks for. */
    public boolean canDeliver(Order order) {
        return phase() == EGreenhousePhase.SEASON && orders.contains(order) && order.seed().isKnown()
                && stock(order.seed()) >= order.count();
    }

    /** Gives what it asks for and takes its coins; false, and nothing moves, unless {@link #canDeliver}. */
    public boolean deliver(Order order) {
        if (!canDeliver(order))
            return false;
        stock.add(order.seed(), -order.count());
        coins += order.pays();
        orders.remove(order);
        ++delivered;
        ++version;
        return true;
    }

    /** Sells the stock at the base price, and gives what it brought. What is not known is neither sold nor lost. */
    public int sellStock() {
        int value = stockValue();
        if (value == 0)
            return 0;
        coins += value;
        clearStock();
        ++version;
        return value;
    }

    private void clearStock() {
        for (Seed seed : catalog.seeds())
            stock.remove(seed);
    }

    // ---- State ----

    public EGreenhousePhase phase() { return time < seconds ? EGreenhousePhase.SEASON : EGreenhousePhase.RESULT; }

    /** Its number since the game began, from 1; 0 before the first one. */
    public int season() { return season; }

    /** Moves when anything else than the time does: a bed, the orders, the coins, the stock, the seed in hand. */
    public int version() { return version; }

    public EBedState state(int bed) {
        Seed seed = planted[bed];
        if (seed == null)
            return EBedState.EMPTY;
        if (!seed.isKnown())
            return EBedState.UNKNOWN;
        // As changesAt: the same sums, so that a change is never seen before its time nor after
        double ripe = plantedAt[bed] + seed.growth();
        return time < ripe ? EBedState.GROWING : time < ripe + seed.ripeness() ? EBedState.RIPE : EBedState.WITHERED;
    }

    /** The seeds of the greenhouse. */
    public SeedCatalog catalog() { return catalog; }

    /** What is planted there, withered or not known included; null for an empty bed. */
    public Seed planted(int bed) { return planted[bed]; }

    /** From 0, just planted, to 1, ripe; 0 for an empty bed, or one that is not known. */
    public float progress(int bed) {
        Seed seed = planted[bed];
        return seed == null || !seed.isKnown() ? 0 : (float) Math.min(1, (time - plantedAt[bed]) / seed.growth());
    }

    /** Seconds before it ripens or withers; 0 for a bed that waits for the player. */
    public float secondsLeft(int bed) {
        double change = changesAt(bed);
        return change == Double.POSITIVE_INFINITY ? 0 : (float) (change - time);
    }

    public float secondsLeft() { return (float) (seconds - time); }

    public float secondsLeft(Order order) { return (float) Math.max(0, order.end() - time); }

    public Seed hand() { return hand; }

    public int coins() { return coins; }

    public boolean isGoalReached() { return coins >= GOAL; }

    /** Harvested, neither delivered nor sold. */
    public int stock(Seed seed) { return stock.count(seed); }

    GreenhouseStock stock() { return stock; }

    /** Harvested from seeds that are not known any more, kept until their mod is back. */
    public int unknownStock() { return stock.unknown(catalog); }

    /** What {@link #sellStock} would bring, in coins. */
    public int stockValue() {
        int value = 0;
        for (Seed seed : catalog.seeds())
            value += stock(seed) * seed.sale();
        return value;
    }

    /** Those that wait, the oldest first; unmodifiable. */
    public List<Order> orders() { return ordersView; }

    /** The orders received since the start, those turned away left out. */
    public int arrived() { return arrived; }

    public int delivered() { return delivered; }

    public int count(EBedState state) {
        int count = 0;
        for (int bed = 0; bed < BEDS; ++bed) {
            if (state(bed) == state)
                ++count;
        }
        return count;
    }

    /** Everything the rest of the game depends on, in a line. */
    public String trace() {
        StringBuilder beds = new StringBuilder();
        for (int bed = 0; bed < BEDS; ++bed) {
            if (planted[bed] != null)
                beds.append(' ').append(bed).append(planted[bed].label().charAt(0)).append(plantedAt[bed]);
        }
        return phase() + " " + time + "/" + seconds + " coins " + coins + " hand " + hand + " stock "
                + stock + " orders " + orders + " next " + nextOrder + " beds"
                + (beds.length() == 0 ? " none" : beds);
    }
}
