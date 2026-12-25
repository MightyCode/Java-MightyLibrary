package com.example.coins;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.CircleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector2i;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_UP;

// The only scene of the game: a square moved with the arrow keys collects coins
public class CoinScene extends Scene {
    // @start region=scene-fields
    // Side of the player's square, in pixels
    private static final float PLAYER_SIZE = 40;

    private RectangleRenderer player;
    // Top left corner of the player's square
    private final Vector2f playerPosition = new Vector2f(100, 100);
    // @end

    // @start region=keyboard-fields
    // Pixels per second
    private static final float PLAYER_SPEED = 300;
    // @end

    // @start region=score-fields
    private static final float COIN_RADIUS = 14;

    private CircleRenderer coin;
    private Text scoreText;
    private int score;
    // @end

    // Once the scene is ready: creates what it draws
    @Override
    public void launch(String[] args) {
        // @start region=scene-launch
        setClearColor(0.1f, 0.12f, 0.18f);

        player = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        player.setColorMode(new Color4f(0.95f, 0.6f, 0.2f, 1f));
        player.setSizePix(PLAYER_SIZE, PLAYER_SIZE);
        player.setPosition(playerPosition);
        // Drawn by super.display(), released when the scene ends
        addDisplayable(player);
        // @end

        // @start region=score-launch
        coin = new CircleRenderer();
        coin.setColorMode(new Color4f(1f, 0.85f, 0.1f, 1f));
        coin.setRadius(COIN_RADIUS);
        placeCoin();
        addDisplayable(coin);

        scoreText = new Text()
                .setFont(EngineResources.DEFAULT_FONT)
                .setFontSize(32)
                .setColor(new Color4f(1f, 1f, 1f, 1f))
                .setReference(EDirection.LeftUp)
                .setPosition(new Vector2f(16, 12))
                .setText("Score: 0");
        addDisplayable(scoreText);
        // @end
    }

    // At each tick of the game
    @Override
    public void update() {
        super.update();

        // @start region=keyboard
        KeyboardManager keyboard = context().getKeyboardManager();
        // The distance covered during this tick
        float step = PLAYER_SPEED * GameTime.DeltaTime();

        if (keyboard.getKeyState(GLFW_KEY_LEFT))
            playerPosition.x -= step;
        if (keyboard.getKeyState(GLFW_KEY_RIGHT))
            playerPosition.x += step;
        // The y axis goes down: (0, 0) is the top left corner of the window
        if (keyboard.getKeyState(GLFW_KEY_UP))
            playerPosition.y -= step;
        if (keyboard.getKeyState(GLFW_KEY_DOWN))
            playerPosition.y += step;

        // Kept in the window
        Vector2i size = windowSize();
        playerPosition.x = Math.max(0, Math.min(playerPosition.x, size.x - PLAYER_SIZE));
        playerPosition.y = Math.max(0, Math.min(playerPosition.y, size.y - PLAYER_SIZE));
        player.setPosition(playerPosition);
        // @end

        // @start region=score-update
        if (touchesPlayer()) {
            score++;
            scoreText.setText("Score: " + score);
            placeCoin();
        }
        // @end
    }

    // At each frame
    @Override
    public void display() {
        // @start region=scene-display
        setVirtualScene();
        clear();
        super.display();
        setAndDisplayRealScene();
        // @end
    }

    // @start region=score-coin
    // A new position at random, the whole coin in the window, never on the square (a point for free)
    private void placeCoin() {
        Vector2i size = windowSize();
        SeededRandom random = engine().random().game();
        do {
            coin.setPosition(new Vector2f(
                    random.range(COIN_RADIUS, size.x - COIN_RADIUS),
                    random.range(COIN_RADIUS, size.y - COIN_RADIUS)));
        } while (touchesPlayer());
    }

    // The coin is touched when its center is close enough to the center of the square
    private boolean touchesPlayer() {
        float centerX = playerPosition.x + PLAYER_SIZE / 2;
        float centerY = playerPosition.y + PLAYER_SIZE / 2;
        return coin.get2DPosition().distance(centerX, centerY) < PLAYER_SIZE / 2 + COIN_RADIUS;
    }
    // @end

    // @start region=keyboard-size
    // The size of the drawing area, in pixels
    private Vector2i windowSize() {
        return context().getWindow().getInfo().getVirtualSizeRef();
    }
    // @end

    // For the tests: where the player is
    Vector2f playerPosition() {
        return new Vector2f(playerPosition);
    }
}
