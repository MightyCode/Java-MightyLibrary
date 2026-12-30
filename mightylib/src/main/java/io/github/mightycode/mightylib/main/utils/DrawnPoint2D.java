package io.github.mightycode.mightylib.main.utils;

import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;
import org.joml.Vector2fc;

/**
 * A point the game moves itself at each tick (neither a body nor an entity: a renderer placed by hand, the value of a
 * tweening) and draws between its two last places: {@link #set} in the update, {@link #drawPosition} in the display. A
 * camera may follow it. It is a {@link DrawnValue} per axis: same clock, same rules.
 */
public final class DrawnPoint2D implements ITarget2D {
    private final DrawnValue x;
    private final DrawnValue y;

    /**
     * At this point, in the time of the game of the engine of the current thread.
     *
     * @throws IllegalStateException outside the thread of an engine
     */
    public DrawnPoint2D(float x, float y) {
        this.x = new DrawnValue(x);
        this.y = new DrawnValue(y);
    }

    /** The clock whose ticks move the point, see {@link DrawnValue#setClock}. */
    public DrawnPoint2D setClock(IClock clock) {
        x.setClock(clock);
        y.setClock(clock);
        return this;
    }

    /** The place of this tick, see {@link DrawnValue#set}. */
    public void set(float x, float y) {
        this.x.set(x);
        this.y.set(y);
    }

    /** The place of this tick, see {@link DrawnValue#set}. */
    public void set(Vector2fc point) {
        set(point.x(), point.y());
    }

    /** This place, drawn at once (a teleport, not a move). */
    public void jumpTo(float x, float y) {
        this.x.jumpTo(x);
        this.y.jumpTo(y);
    }

    @Override
    public void position(Vector2f out) {
        out.set((float) x.value(), (float) y.value());
    }

    @Override
    public void drawPosition(Vector2f out) {
        out.set(x.drawn(), y.drawn());
    }
}
