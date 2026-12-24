package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.Tweening;
import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scheduling.Cooldown;
import io.github.mightycode.mightylib.scheduling.Phases;

/**
 * The example of the page about what happens later: a duel in three phases, a title that fades in a sequence, a wait
 * between two shots, shells that remove themselves. Nothing is drawn: a scene draws its state. Made and updated on the
 * main thread of the engine.
 */
public final class DuelPhases {
    // @start region=enum
    public enum EDuel { COUNTDOWN, FIGHT, RESULT }
    // @end

    // @start region=scene
    public static final class DuelScene extends Scene {
        private DuelPhases duel;

        @Override
        public void launch(String[] args) {
            // The engine moves the phases of a scene, before its update
            duel = new DuelPhases(phases(EDuel.class));
            scheduler().every(1, () -> context().getWindow().setTitle("Shells: " + duel.shells()));
        }

        @Override
        public void update() {
            super.update();
            duel.world().update();
        }

        @Override
        public void unload() {
            super.unload();
            duel.world().unregister();
        }
    }
    // @end

    private static final float SHELL_SECONDS = 2;

    private final Phases<EDuel> phases;
    private final EntityWorld world = new EntityWorld("duel");

    // @start region=cooldown
    private final Cooldown shot = new Cooldown(0.5f);

    /** The key of the shot is held: a shell each half second. */
    public void shoot() {
        if (phases.is(EDuel.FIGHT) && shot.tryUse())
            world.add(new Shell());
    }
    // @end

    private float titleAlpha;
    private int rounds;

    // @start region=phases
    public DuelPhases(Phases<EDuel> phases) {
        this.phases = phases;

        phases.phase(EDuel.COUNTDOWN)
                .onEnter(this::showTitle);
        phases.phase(EDuel.FIGHT)
                .onEnter(() -> ++rounds)
                .onUpdate(this::fight)
                .onExit(world::clear);
        phases.phase(EDuel.RESULT)
                .onEnter(() -> phases.scheduler().after(3, () -> phases.go(EDuel.COUNTDOWN)));

        phases.go(EDuel.COUNTDOWN);
    }
    // @end

    // @start region=sequence
    private void showTitle() {
        phases.scheduler().sequence()
                .play(fade(0, 1), alpha -> titleAlpha = alpha)
                .delay(1.5)
                .play(fade(1, 0), alpha -> titleAlpha = alpha)
                .run(() -> phases.go(EDuel.FIGHT))
                .start();
    }

    private static Tweening<Float> fade(float from, float to) {
        return new FloatTweening()
                .setTweeningValues(ETweeningType.Quadratic, ETweeningBehaviour.Out)
                .initTwoValue(0.25f, from, to);
    }
    // @end

    // @start region=fight
    private void fight(float seconds) {
        // A round lasts ten seconds at most
        if (phases.elapsed() >= 10)
            phases.go(EDuel.RESULT);
    }
    // @end

    // @start region=entity
    private static final class Shell extends Entity {
        Shell() {
            super("shell");
            scheduler().after(SHELL_SECONDS, this::removeFromWorld);
        }
    }
    // @end

    public EntityWorld world() {
        return world;
    }

    public int shells() {
        return world.size();
    }

    public float titleAlpha() {
        return titleAlpha;
    }

    public int rounds() {
        return rounds;
    }
}
