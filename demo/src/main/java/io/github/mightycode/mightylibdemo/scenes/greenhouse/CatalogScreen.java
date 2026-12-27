package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.GreenhousePlugin;

import java.util.ArrayList;
import java.util.List;

/** The seeds, what they cost, how long they grow and what they are sold for: the one validated is taken in hand. */
public final class CatalogScreen extends GreenhousePanel {
    private final List<Button> seeds = new ArrayList<>();

    public CatalogScreen(GreenhouseLevel level, GreenhouseLook look) {
        super(level, look, GreenhousePlugin.CATALOG, EDirection.Right, 800, 16, 464, 276);
    }

    @Override
    protected void launch() {
        text(MARGIN, 12, GreenhouseLook.LARGE, ColorList.White()).setText("Catalog");
        for (ESeed seed : ESeed.values()) {
            seeds.add(group().add(button(seed.label() + ": " + seed.price() + " coins, " + (int) seed.growth()
                    + " s, sold " + seed.sale(), 72 + seed.ordinal() * (BUTTON_HEIGHT + 12f))));
        }
        group().select(seeds.get(level.hand().ordinal()));
    }

    @Override
    void refresh() {
        // The catalog never changes
    }

    @Override
    protected void update() {
        super.update();
        int chosen = seeds.indexOf(group().activated());
        if (chosen < 0)
            return;
        level.hold(ESeed.values()[chosen]);
        close();
    }
}
