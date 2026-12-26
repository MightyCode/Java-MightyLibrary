package io.github.mightycode.mightylibdemo.scenes.duel;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

/**
 * The pause of Duel2D when a player loses their gamepad: a free device that fires takes the seat and closes it (that
 * press shoots nothing). Going back, or Start, plays on with the seat empty.
 */
public final class SeatLostScreen extends Screen {
    private static final int FONT_SIZE = 40;

    private final DuelSeats seats;
    // Who the text names: another one when both gamepads are lost and the first is back
    private int player;
    private Text text;

    public SeatLostScreen(DuelSeats seats) {
        this.seats = seats;
        player = seats.lostPlayer();
        setVeil(new Color4f(0, 0, 0, 0.6f), 0.2f);
    }

    @Override
    protected void launch() {
        text = new Text();
        text.setReferenceCamera(screenCamera2D());
        text.setFontSize(FONT_SIZE).setReference(EDirection.None).setAlignment(ETextAlignment.Center)
                .setColor(ColorList.White())
                .setPosition(new Vector2f(screenCamera2D().getViewWidth(), screenCamera2D().getViewHeight()).mul(0.5f))
                .setText(message());
    }

    private String message() {
        return "Player " + (player + 1) + " lost their gamepad\nPress fire on a free device to come back";
    }

    /** The player the screen waits for, from 0. */
    public int player() { return player; }

    @Override
    protected void update() {
        // The scene reads nothing under this screen: the arrivals are read here
        seats.join();
        if (!seats.isGamepadLost()) {
            close();
        } else if (seats.lostPlayer() != player) {
            player = seats.lostPlayer();
            text.setText(message());
        }
    }

    @Override
    protected void back() {
        seats.forgetLostGamepads();
        super.back();
    }

    @Override
    protected void display() { text.display(); }

    @Override
    protected void unload() { text.unload(); }
}
