package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.DrawnPoint2D;
import io.github.mightycode.mightylib.main.utils.DrawnValue;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import io.github.mightycode.mightylib.registry.Identifier;
import org.joml.Vector2f;

/**
 * The example of the page about the time of the game: what the update of a scene does with it. A pause menu that keeps
 * moving, a hit stop, a slow motion, a world paused alone. Made and updated on the main thread of the engine.
 */
public final class GameClock {
    // @start region=worlds
    // Both follow the time of the game of the engine: nothing to give them
    private final ArcadeWorld2D physics = new ArcadeWorld2D("level");
    private final EntityWorld world = new EntityWorld("level");
    // @end

    // @start region=child
    // A row of crates with its own clock: a child of the time of the game, paused alone
    private final Clock rowClock = Engine.current().time().game().child();
    private final ArcadeWorld2D rowPhysics = new ArcadeWorld2D("row").setClock(rowClock);
    // @end

    private float menuTime;

    // @start region=update
    public void update(boolean pausePressed) {
        Clock game = Engine.current().time().game();
        if (pausePressed) {
            if (game.isPaused())
                game.resume();
            else
                game.pause();
        }

        // In a pause, the worlds call nothing and step nothing
        physics.step();
        world.update();
        rowPhysics.step();

        // The menu moves in real time: it keeps pulsing in the pause
        if (game.isPaused())
            menuTime += GameTime.RealDeltaTime();
    }
    // @end

    // @start region=names
    private static final Identifier DIALOG = Identifier.of("mygame", "dialog");

    // The dialog pauses the game under its own name: closing the pause menu over it does not lift it
    public void showDialog(boolean shown) {
        Clock game = Engine.current().time().game();
        if (shown)
            game.pause(DIALOG);
        else
            game.resume(DIALOG);
    }
    // @end

    // @start region=hit
    // A hit: the game stops for 80 real milliseconds, the sounds and the menu go on
    public void onHit() {
        Engine.current().time().game().freeze(0.08f);
    }
    // @end

    // @start region=slow
    public void slowMotion(boolean on) {
        Engine.current().time().game().setScale(on ? 0.5f : 1f);
    }
    // @end

    // @start region=enemy
    // A spell: this enemy at a third of the speed of the others, its body, its script and its animation with it
    public static void slowDown(Entity enemy, boolean on) {
        enemy.setTimeScale(on ? 0.33f : 1f);
    }
    // @end

    // @start region=drawn
    // A lamp the game moves itself, neither a body nor an entity: set at each tick, drawn between two
    private final DrawnPoint2D lamp = new DrawnPoint2D(4, 2);
    private final DrawnValue lampAngle = new DrawnValue(0);

    // In the update of the scene
    public void swingLamp(FloatTweening swing) {
        swing.update();
        lampAngle.set(swing.value());
        lamp.set(4 + (float) Math.sin(swing.value()), 2);
    }

    // In its display: where the renderer of the lamp goes, and its angle
    public float placeLamp(Vector2f out) {
        lamp.drawPosition(out);
        return lampAngle.drawn();
    }
    // @end

    // @start region=row
    public void pauseRow(boolean paused) {
        if (paused)
            rowClock.pause();
        else
            rowClock.resume();
    }
    // @end

    // @start region=pitch
    // Half the speed: an octave lower and twice as long, for the sounds of the world only
    public static boolean soundsSlowDownWithTheGame() {
        return Engine.current().sound().setNodePitchFollowsGameTime("sfx", true);
    }
    // @end

    // @start region=sounds
    // The sounds of the world pause with the game, the music under another node goes on
    public static boolean soundsFollowTheGame() {
        return Engine.current().sound().setNodeFollowsGameTime("sfx", true);
    }
    // @end

    public float menuTime() {
        return menuTime;
    }

    public long steps() {
        return physics.stepCount();
    }

    public long rowSteps() {
        return rowPhysics.stepCount();
    }

    // In the unload of the scene: the time of the game is the one of the engine, the next scene finds it as it is
    public void unload() {
        Clock game = Engine.current().time().game();
        game.resume();
        game.resume(DIALOG);
        game.setScale(1f);
        physics.unregister();
        rowPhysics.unregister();
        world.unregister();
    }
}
