package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.GreenhousePlugin;

import java.util.function.IntConsumer;

/**
 * The sheet of a bed that goes on living: its action is given and taken back as the plant grows, under the selection of
 * the player. The catalog opens over it.
 */
public final class BedScreen extends GreenhousePanel {
    private final int bed;
    private final IntConsumer act;
    private final Runnable openCatalog;
    private Text plant, time, notes;
    private Button action, seed, close;

    /**
     * @param act         does the obvious action on the bed
     * @param openCatalog opens the catalog over the panel
     */
    public BedScreen(GreenhouseLevel level, GreenhouseLook look, int bed, IntConsumer act, Runnable openCatalog) {
        super(level, look, GreenhousePlugin.DETAILS, EDirection.Down, 800, 404, 464, 300);
        this.bed = bed;
        this.act = act;
        this.openCatalog = openCatalog;
    }

    @Override
    protected void launch() {
        text(MARGIN, 12, GreenhouseLook.LARGE, ColorList.White()).setText("Bed " + (bed + 1));
        plant = text(MARGIN, 64, GreenhouseLook.SMALL, ColorList.White());
        time = text(MARGIN, 92, GreenhouseLook.SMALL, GreenhouseLook.DIMMED);
        notes = text(MARGIN, 114, GreenhouseLook.SMALL, GreenhouseLook.DIMMED);
        action = group().add(button("", 136));
        seed = group().add(button("Choose a seed", 184));
        close = group().add(button("Close", 232));
        refresh();
        group().select(action.isEnabled() ? action : seed);
    }

    @Override
    void refresh() {
        EBedState state = level.state(bed);
        int left = (int) Math.ceil(level.secondsLeft(bed));
        switch (state) {
            case EMPTY:
                show("Nothing planted", "", "Plant: " + level.hand().label() + " -" + level.hand().price(),
                        level.coins() >= level.hand().price());
                break;
            case GROWING:
                show(level.planted(bed).label(), "Ripe in " + left + " s", "Growing", false);
                break;
            case RIPE:
                show(level.planted(bed).label() + ", ripe", "Withers in " + left + " s", "Harvest", true);
                break;
            case UNKNOWN:
                show(level.planted(bed).label(), "From " + level.planted(bed).identifier().namespace()
                        + ", which is not there", "Pull it out", true);
                break;
            default:
                show(level.planted(bed).label() + ", withered", "", "Clear", true);
                break;
        }
    }

    private void show(String planted, String left, String label, boolean enabled) {
        plant.setText(planted);
        time.setText(left);
        action.setText(label).setEnabled(enabled);
        // What the mods say of what is planted, or of what would be
        Seed told = level.planted(bed) == null ? level.hand() : level.planted(bed);
        notes.setText(told.isKnown() ? level.catalog().notes(told) : "");
    }

    @Override
    protected void update() {
        // Before the texts are written again: at once, not at the next tick
        GUI activated = group().activated();
        if (activated == action)
            act.accept(bed);
        else if (activated == seed)
            openCatalog.run();
        else if (activated == close)
            close();
        super.update();
    }

    /** The button of the obvious action, disabled while the plant grows. */
    public Button action() { return action; }

    /** The button that opens the catalog. */
    public Button seed() { return seed; }

    public int bed() { return bed; }
}
