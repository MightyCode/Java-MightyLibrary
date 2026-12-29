package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.replay.Replays;
import io.github.mightycode.mightylib.scenes.Scene;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.*;

/**
 * The example of the guide about replays: a roof slides under the hail to protect the garden. The rules are plain
 * fields of the scene, that the engine does not know: a check compares them at each tick of a replay.
 */
public class HailRun extends Scene {
    // @start region=name
    private static final Identifier GARDEN = Identifier.parse("manual:garden");
    // @end
    private static final float SPEED = 200;
    private static final float ROOF_WIDTH = 60;
    private static final float WIDTH = 480;
    private static final float GROUND = 270;

    private static final class Hailstone {
        float x, y;
    }

    private final List<Hailstone> stones = new ArrayList<>();
    private float roof = WIDTH / 2;
    private int flowers = 20;

    // @start region=check
    @Override
    public void launch(String[] args) {
        // The rules of this scene, compared too at each tick of a replay
        engine().replays().addCheck(GARDEN, hash -> hash.add(flowers).add(roof).add(stones.size()));
    }
    // @end

    // @start region=update
    @Override
    public void update() {
        super.update();
        // The draws and the time of the engine: a replay finds them again. Math.random() or System.nanoTime() would
        // give something else each time
        SeededRandom random = engine().random().game();
        float seconds = engine().time().deltaTime();

        if (random.chance(3 * seconds)) {
            Hailstone stone = new Hailstone();
            stone.x = random.range(0f, WIDTH);
            stones.add(stone);
        }
        // @end
        if (inputs().getKeyboardManager().getKeyState(GLFW_KEY_LEFT))
            roof -= SPEED * seconds;
        if (inputs().getKeyboardManager().getKeyState(GLFW_KEY_RIGHT))
            roof += SPEED * seconds;

        for (Hailstone stone : stones) {
            stone.y += SPEED * seconds;
            if (stone.y >= GROUND && Math.abs(stone.x - roof) > ROOF_WIDTH / 2)
                --flowers;
        }
        stones.removeIf(stone -> stone.y >= GROUND);

        if (inputs().getKeyboardManager().keyPressed(GLFW_KEY_F9))
            reportBug();
    }

    // @start region=save
    // On a key of the testers of the game: the run as it was played, in a file to send with their message
    private void reportBug() {
        Replays replays = engine().replays();
        if (!replays.isRecording())
            return;
        try {
            replays.save(replays.take(), "bug");
        } catch (IOException e) {
            // Nothing to send: the game goes on
        }
    }
    // @end

    public int flowers() {
        return flowers;
    }
}
