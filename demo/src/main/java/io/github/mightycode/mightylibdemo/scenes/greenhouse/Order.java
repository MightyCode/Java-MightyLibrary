package io.github.mightycode.mightylibdemo.scenes.greenhouse;

/** What a customer waits for until its end. By identity: two customers may want the same thing. */
public final class Order {
    private final ESeed seed;
    private final int count, bonus;
    // The time of the level when the customer leaves
    private final double end;

    Order(ESeed seed, int count, int bonus, double end) {
        this.seed = seed;
        this.count = count;
        this.bonus = bonus;
        this.end = end;
    }

    public ESeed seed() { return seed; }

    public int count() { return count; }

    /** In coins, over the sale of what it takes. */
    public int bonus() { return bonus; }

    /** In coins, the bonus included. */
    public int pays() { return count * seed.sale() + bonus; }

    double end() { return end; }

    @Override
    public String toString() { return count + " " + seed + " +" + bonus + "@" + Math.round(end * 10) / 10.0; }
}
