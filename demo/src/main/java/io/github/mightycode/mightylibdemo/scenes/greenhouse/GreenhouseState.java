package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.saves.SavedObject;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Objects;

/**
 * A season as it is at a moment, all but the stock ({@link GreenhouseStock}): what {@link GreenhouseLevel#state} gives
 * and {@link GreenhouseLevel#restore} takes. It never changes: the scene puts a new one in the save before each write.
 * One that the rules can't have made is refused, or the game would go wrong later. The seeds are identifiers: one that
 * no plugin brings any more stays as it is.
 */
public final class GreenhouseState {
    public static final SavedObject<GreenhouseState> SAVED = SavedObject.of("greenhouse:season",
            GreenhouseState::NotStarted, GreenhouseState::FromJson, GreenhouseState::toJson);

    // What is planted in a bed, and the time it was
    static final class Plant {
        final int bed;
        final Identifier seed;
        final double at;

        Plant(int bed, Identifier seed, double at) {
            this.bed = bed;
            this.seed = Objects.requireNonNull(seed, "seed");
            this.at = at;
        }
    }

    // An order that waits, as Order without the seed of the catalog
    static final class Waiting {
        final Identifier seed;
        final int count, bonus;
        final double end;

        Waiting(Identifier seed, int count, int bonus, double end) {
            this.seed = Objects.requireNonNull(seed, "seed");
            this.count = count;
            this.bonus = bonus;
            this.end = end;
        }
    }

    final int season, coins, arrived, delivered;
    final float seconds;
    final double time, nextOrder;
    final Identifier hand;
    final List<Plant> plants;
    final List<Waiting> orders;
    final long random;

    GreenhouseState(int season, float seconds, double time, double nextOrder, int coins, int arrived, int delivered,
                    Identifier hand, List<Plant> plants, List<Waiting> orders, long random) {
        this.season = season;
        this.seconds = seconds;
        this.time = time;
        this.nextOrder = nextOrder;
        this.coins = coins;
        this.arrived = arrived;
        this.delivered = delivered;
        this.hand = Objects.requireNonNull(hand, "hand");
        this.plants = List.copyOf(plants);
        this.orders = List.copyOf(orders);
        this.random = random;
        check();
    }

    private void check() {
        require(season >= 0 && coins >= 0 && arrived >= 0 && delivered >= 0, "a count below zero");
        require(Float.isFinite(seconds) && time >= 0 && time <= seconds, "a time out of the season");
        // The rules draw all the orders that are late: one too far back would never end
        require(Double.isFinite(nextOrder) && nextOrder > time, "a next order in the past");
        BitSet beds = new BitSet(GreenhouseLevel.BEDS);
        for (Plant plant : plants) {
            require(plant.bed >= 0 && plant.bed < GreenhouseLevel.BEDS, "no bed " + plant.bed);
            require(!beds.get(plant.bed), "two plants in the bed " + plant.bed);
            require(plant.at >= 0 && plant.at <= time, "a plant of another time in the bed " + plant.bed);
            beds.set(plant.bed);
        }
        require(orders.size() <= GreenhouseLevel.MAX_ORDERS, "too many orders");
        for (Waiting order : orders)
            require(order.count > 0 && order.bonus >= 0 && Double.isFinite(order.end), "a wrong order of " + order.seed);
    }

    private static void require(boolean right, String problem) {
        if (!right)
            throw new IllegalArgumentException("Not a season of the greenhouse: " + problem);
    }

    // A game whose first season is to start
    private static GreenhouseState NotStarted() {
        return new GreenhouseState(0, 0, 0, GreenhouseLevel.FIRST_ORDER, GreenhouseLevel.START_COINS, 0, 0,
                Seed.LETTUCE.identifier(), List.of(), List.of(), 0);
    }

    /** False for a new game: it has no season to go on with yet. */
    public boolean isStarted() { return season > 0; }

    // ---- JSON ----

    private static GreenhouseState FromJson(JSONObject json) {
        List<Plant> plants = new ArrayList<>();
        JSONArray beds = json.getJSONArray("beds");
        for (int i = 0; i < beds.length(); ++i) {
            JSONObject plant = beds.getJSONObject(i);
            plants.add(new Plant(SavedNumbers.Int(plant, "bed"), Seed(plant, "seed"),
                    SavedNumbers.Finite(plant, "at")));
        }
        List<Waiting> orders = new ArrayList<>();
        JSONArray waiting = json.getJSONArray("orders");
        for (int i = 0; i < waiting.length(); ++i) {
            JSONObject order = waiting.getJSONObject(i);
            orders.add(new Waiting(Seed(order, "seed"), SavedNumbers.Int(order, "count"),
                    SavedNumbers.Int(order, "bonus"), SavedNumbers.Finite(order, "end")));
        }
        return new GreenhouseState(SavedNumbers.Int(json, "season"), (float) SavedNumbers.Finite(json, "seconds"),
                SavedNumbers.Finite(json, "time"), SavedNumbers.Finite(json, "nextOrder"),
                SavedNumbers.Int(json, "coins"), SavedNumbers.Int(json, "arrived"),
                SavedNumbers.Int(json, "delivered"), Seed(json, "hand"), plants, orders,
                SavedNumbers.Long(json, "random"));
    }

    private static Identifier Seed(JSONObject json, String key) { return Identifier.parse(json.getString(key)); }

    private JSONObject toJson() {
        JSONArray beds = new JSONArray();
        for (Plant plant : plants)
            beds.put(new JSONObject().put("bed", plant.bed).put("seed", plant.seed.toString()).put("at", plant.at));
        JSONArray waiting = new JSONArray();
        for (Waiting order : orders)
            waiting.put(new JSONObject().put("seed", order.seed.toString()).put("count", order.count)
                    .put("bonus", order.bonus).put("end", order.end));
        return new JSONObject().put("season", season).put("seconds", seconds).put("time", time)
                .put("nextOrder", nextOrder).put("coins", coins).put("arrived", arrived).put("delivered", delivered)
                .put("hand", hand.toString()).put("beds", beds).put("orders", waiting).put("random", random);
    }
}
