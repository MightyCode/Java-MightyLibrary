package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylibdemo.main.GreenhousePlugin;

/**
 * The state of the game beside the grid: the coins, the time left, the seed in hand, the stock, the inputs of the game,
 * and the last thing that happened. Its texts are written again when the level changed, when a second went by, or when
 * the player changed an input or took another device.
 */
public final class GreenhouseHud {
    private static final float SAID_SECONDS = 2.5f;

    private final GreenhouseLevel level;
    private final IInputs inputs;
    private final Text coins, time, hand, stock, keys, said;
    private final Text[] texts;
    private int shownVersion = -1, shownSeconds = -1, shownKeys = -1;
    private float saidLeft;

    public GreenhouseHud(GreenhouseLevel level, IInputs inputs, Camera2D screen, float left) {
        this.level = level;
        this.inputs = inputs;
        Color4f white = ColorList.White();
        coins = GreenhouseLook.text(screen, left, 16, GreenhouseLook.LARGE, white);
        time = GreenhouseLook.text(screen, left, 64, GreenhouseLook.LARGE, white);
        hand = GreenhouseLook.text(screen, left, 120, GreenhouseLook.SMALL, white);
        stock = GreenhouseLook.text(screen, left, 160, GreenhouseLook.SMALL, white);
        keys = GreenhouseLook.text(screen, left, 572, GreenhouseLook.SMALL, GreenhouseLook.DIMMED);
        said = GreenhouseLook.text(screen, left, 660, GreenhouseLook.SMALL, new Color4f(1f, 0.85f, 0.35f, 1f));
        texts = new Text[]{coins, time, hand, stock, keys, said};
    }

    /** After the tick of the level; the seconds are those of the game. */
    public void update(float seconds) {
        if (saidLeft > 0) {
            saidLeft -= seconds;
            if (saidLeft <= 0)
                said.setText("");
        }

        int left = (int) Math.ceil(level.secondsLeft());
        if (left != shownSeconds) {
            shownSeconds = left;
            time.setText("Time " + GreenhouseLook.time(left));
        }
        if (level.version() == shownVersion)
            return;
        shownVersion = level.version();
        coins.setText("Coins " + level.coins() + "/" + GreenhouseLevel.GOAL);
        hand.setText("In hand: " + level.hand().label() + ", " + level.hand().price() + " coins");
        StringBuilder harvested = new StringBuilder("Stock");
        for (Seed seed : level.catalog().seeds())
            harvested.append('\n').append(seed.label()).append("  ").append(level.stock(seed));
        int unknown = level.unknownStock();
        if (unknown > 0)
            harvested.append("\nUnknown  ").append(unknown);
        stock.setText(harvested.toString());
    }

    /** Written for a moment. */
    public void say(String words) {
        said.setText(words);
        saidLeft = SAID_SECONDS;
    }

    private void showKeys() {
        if (shownKeys == inputs.textsVersion())
            return;
        shownKeys = inputs.textsVersion();
        keys.setText(inputs.text(GreenhousePlugin.CATALOG) + ": catalog\n"
                + inputs.text(GreenhousePlugin.ORDERS) + ": orders\n"
                + inputs.text(GreenhousePlugin.DETAILS) + ": bed\n"
                + inputs.text(MenuActions.PREVIOUS_PAGE) + " " + inputs.text(MenuActions.NEXT_PAGE) + ": view");
    }

    public void display() {
        // Not in update: the pause, where the player changes them, is drawn over this
        showKeys();
        for (Text text : texts)
            text.display();
    }

    public void unload() {
        for (Text text : texts)
            text.unload();
    }
}
