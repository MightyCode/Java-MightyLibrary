package io.github.mightycode.mightylibdemo.scenes.greenhouse;

/** The seeds of the catalog, from the quick and cheap one to the slow and dear one. */
public enum ESeed {
    LETTUCE("Lettuce", 2, 8, 12, 4),
    CARROT("Carrot", 4, 15, 15, 9),
    TOMATO("Tomato", 8, 25, 15, 20),
    PUMPKIN("Pumpkin", 15, 45, 20, 42);

    private final String label;
    private final int price, sale;
    private final float growth, ripeness;

    ESeed(String label, int price, float growth, float ripeness, int sale) {
        this.label = label;
        this.price = price;
        this.growth = growth;
        this.ripeness = ripeness;
        this.sale = sale;
    }

    public String label() { return label; }

    /** In coins, to plant it. */
    public int price() { return price; }

    /** Seconds from the planting to the harvest. */
    public float growth() { return growth; }

    /** Seconds it stays ripe before it withers. */
    public float ripeness() { return ripeness; }

    /** In coins, for one harvested. */
    public int sale() { return sale; }
}
