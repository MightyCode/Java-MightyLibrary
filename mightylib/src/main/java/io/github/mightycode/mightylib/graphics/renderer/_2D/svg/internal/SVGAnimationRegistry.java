package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/*
 * The players of animations of one engine (SVGAnimationPlayer of the renderers whose file is animated), held weakly:
 * for the counters of stats and the debug command that sets the time of them all (svg-time). Main thread; a forgotten
 * renderer leaves the list at the next registration or count. Counts the animations evaluated in each frame.
 */
public final class SVGAnimationRegistry {
    // What the registry needs of a player
    public interface IPlayer {
        // Plays and may still change
        boolean isRunning();

        // Paused at this time (seconds)
        void debugSeek(float seconds);

        // Playing again from where it is
        void debugResume();
    }

    private final List<WeakReference<IPlayer>> players = new ArrayList<>();
    private int evaluatedThisFrame;
    private int lastFrameEvaluated;
    // The time every player is held at by the debug command, NaN when none: a player registered later follows it
    private float heldTime = Float.NaN;

    public void register(IPlayer player) {
        prune();
        players.add(new WeakReference<>(player));
        if (!Float.isNaN(heldTime))
            player.debugSeek(heldTime);
    }

    private void prune() {
        players.removeIf(reference -> reference.get() == null);
    }

    public void countEvaluated(int animations) {
        evaluatedThisFrame += animations;
    }

    public void beginFrame() {
        lastFrameEvaluated = evaluatedThisFrame;
        evaluatedThisFrame = 0;
    }

    // Players alive
    public int playerCount() {
        prune();
        return players.size();
    }

    // Players that play and may still change
    public int runningCount() {
        int count = 0;
        for (WeakReference<IPlayer> reference : players) {
            IPlayer player = reference.get();
            if (player != null && player.isRunning())
                count++;
        }
        return count;
    }

    // Animations evaluated during the last frame
    public int lastFrameEvaluated() {
        return lastFrameEvaluated;
    }

    // Every player paused at this time; returns how many
    public int holdAll(float seconds) {
        heldTime = seconds;
        prune();
        for (WeakReference<IPlayer> reference : players) {
            IPlayer player = reference.get();
            if (player != null)
                player.debugSeek(seconds);
        }
        return players.size();
    }

    // Every player playing again; returns how many
    public int resumeAll() {
        heldTime = Float.NaN;
        prune();
        for (WeakReference<IPlayer> reference : players) {
            IPlayer player = reference.get();
            if (player != null)
                player.debugResume();
        }
        return players.size();
    }

    // The time held by the debug command, NaN when none
    public float heldTime() {
        return heldTime;
    }
}
