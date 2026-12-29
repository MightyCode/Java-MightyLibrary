package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.registry.Identifier;

import java.util.Objects;

/**
 * A seed of the catalog ({@link SeedCatalog}), of the game or of a mod: its identifier is what a save keeps of it. By
 * identity, one constant each; {@link #isKnown} is false for what a save names and no plugin brings any more.
 */
public final class Seed {
    public static final Seed LETTUCE = of("greenhouse:lettuce", "Lettuce", 2, 8, 12, 4, 0);
    public static final Seed CARROT = of("greenhouse:carrot", "Carrot", 4, 15, 15, 9, 1);
    public static final Seed TOMATO = of("greenhouse:tomato", "Tomato", 8, 25, 15, 20, 2);
    public static final Seed PUMPKIN = of("greenhouse:pumpkin", "Pumpkin", 15, 45, 20, 42, 3);

    private final Identifier identifier;
    private final String label;
    private final int price, sale, drawing;
    private final float growth, ripeness;
    private final boolean known;

    private Seed(Identifier identifier, String label, int price, float growth, float ripeness, int sale, int drawing,
                 boolean known) {
        this.identifier = Objects.requireNonNull(identifier, "identifier");
        this.label = Objects.requireNonNull(label, "label");
        this.price = price;
        this.growth = growth;
        this.ripeness = ripeness;
        this.sale = sale;
        this.drawing = drawing;
        this.known = known;
    }

    /**
     * @param identifier in the namespace of the plugin that brings it; it never changes: the saves hold it
     * @param price      in coins, to plant it
     * @param growth     seconds from the planting to the harvest
     * @param ripeness   seconds it stays ripe before it withers
     * @param sale       in coins, for one harvested
     * @param drawing    the place of its plant in the image of the beds (tools/generate_greenhouse_images.py), from 0
     */
    public static Seed of(String identifier, String label, int price, float growth, float ripeness, int sale,
                          int drawing) {
        if (price <= 0 || growth <= 0 || ripeness <= 0 || sale <= 0 || drawing < 0 || drawing >= BedDrawings.PLANTS)
            throw new IllegalArgumentException("Not a seed: " + identifier);
        return new Seed(Identifier.parse(identifier), label, price, growth, ripeness, sale, drawing, true);
    }

    // What a mod taken out left in a save: only its identifier is known, that the next write keeps
    static Seed Unknown(Identifier identifier) { return new Seed(identifier, "Unknown plant", 0, 0, 0, 0, 0, false); }

    public Identifier identifier() { return identifier; }

    /** False when its plugin is not there: it takes its place, but neither ripens nor is sold. */
    public boolean isKnown() { return known; }

    public String label() { return label; }

    /** In coins, to plant it. */
    public int price() { return price; }

    /** Seconds from the planting to the harvest. */
    public float growth() { return growth; }

    /** Seconds it stays ripe before it withers. */
    public float ripeness() { return ripeness; }

    /** In coins, for one harvested. */
    public int sale() { return sale; }

    int drawing() { return drawing; }

    @Override
    public String toString() { return identifier.toString(); }
}
