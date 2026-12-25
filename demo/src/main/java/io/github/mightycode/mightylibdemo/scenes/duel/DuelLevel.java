package io.github.mightycode.mightylibdemo.scenes.duel;

import io.github.mightycode.mightylib.entities.EffectOptions;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.scheduling.Phases;
import io.github.mightycode.mightylib.scheduling.Sequence;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;

import java.util.ArrayList;
import java.util.Random;
import java.util.function.IntConsumer;

/**
 * The duel of Duel2D without GL: two tanks, their lives, the score and the phases of a round. It is given the inputs of
 * each side and knows neither the players nor their devices, and its random draws: the same ones and the same inputs
 * give the same duel. What comes later (countdown, explosions of the end, next
 * round) is asked to the scheduler of the phases, moved by their owner: the scene, a test. Units: the field is
 * {@link #WIDTH} x {@link #HEIGHT}, y down, the tanks under {@link #TOP}. Main thread.
 */
public final class DuelLevel implements AutoCloseable {
    /** The batch that holds the clips of the impacts. */
    public static final String BATCH = "duel";
    /** The set of animations of the impacts, in {@link #BATCH}. */
    public static final String BURSTS = "demoSpark";
    public static final float WIDTH = 40, HEIGHT = 22.5f;
    /** The top of the field, under the scores. */
    public static final float TOP = 4;

    static final int COUNTDOWN_SECONDS = 3;
    static final float RESULT_SECONDS = 3;
    // The bursts of a destroyed tank, one after the other
    private static final int EXPLOSIONS = 5;
    private static final float EXPLOSIONS_SECONDS = 0.15f;
    // The side of the square they are drawn in
    private static final float EXPLOSIONS_SIZE = 1.5f * DuelTank.SIZE;

    private static final String CLIP = "burst";
    // Over the tanks and the shells
    private static final int EFFECTS_LAYER = 1;
    static final EffectOptions IMPACT = new EffectOptions().scale(3).layer(EFFECTS_LAYER);
    private static final EffectOptions EXPLOSION = new EffectOptions().scale(6).speed(0.7f).layer(EFFECTS_LAYER);

    /** How the scene draws what is not an effect, called by the world in its order. */
    public interface IPainter {
        void tank(DuelTank tank);

        void shell(DuelShell shell);
    }

    private final Phases<EDuelPhase> phases;
    private final AnimationSetData bursts;
    private final Random random;
    private final Random effectsRandom;
    private final EntityWorld world = new EntityWorld("duel");
    private final DuelTank[] tanks;
    private final int[] scores = new int[2];
    private String message = "";
    private IPainter painter;
    private IntConsumer hitListener = side -> {};

    /**
     * The duel before its first round, in the phase WAITING until {@link #start}.
     *
     * @param phases moved by the caller, before {@link #update}
     * @param bursts {@link #BURSTS}, loaded
     * @param left   what drives the tank on the left
     * @param right  what drives the tank on the right
     * @param random draws what counts: where the tanks start each round
     * @param effectsRandom draws what is only seen, so that nothing seen changes the rounds
     */
    public DuelLevel(Phases<EDuelPhase> phases, AnimationSetData bursts, IInputs left, IInputs right, Random random,
                     Random effectsRandom) {
        this.phases = phases;
        this.bursts = bursts;
        this.random = random;
        this.effectsRandom = effectsRandom;

        CollisionCategories categories = world.combat().categories();
        int first = categories.bit(DemoPlugin.TANK_LEFT);
        int second = categories.bit(DemoPlugin.TANK_RIGHT);
        tanks = new DuelTank[]{new DuelTank(this, 0, left, first, second), new DuelTank(this, 1, right, second, first)};
        for (DuelTank tank : tanks)
            world.add(tank);

        phases.phase(EDuelPhase.WAITING)
                .onEnter(() -> message = "Press fire to join");
        phases.phase(EDuelPhase.COUNTDOWN)
                .onEnter(this::countDown);
        phases.phase(EDuelPhase.FIGHT)
                .onEnter(() -> message = "")
                .onUpdate(this::fight)
                .onExit(this::removeShells);
        phases.phase(EDuelPhase.RESULT)
                .onEnter(this::finishRound);
        phases.go(EDuelPhase.WAITING);
    }

    /** Both players are there: the countdown of the first round starts. Nothing once started. */
    public void start() {
        if (phases.is(EDuelPhase.WAITING))
            phases.go(EDuelPhase.COUNTDOWN);
    }

    /** The tick of the entities, after the one of the phases; nothing in a pause of the time of the game. */
    public void update() {
        world.update();
    }

    private void countDown() {
        // The same height: the tanks face each other, no side has the advantage
        float y = TOP + random.nextFloat() * (HEIGHT - TOP - DuelTank.SIZE);
        for (DuelTank tank : tanks)
            tank.prepare(y);

        Sequence sequence = phases.scheduler().sequence();
        for (int left = COUNTDOWN_SECONDS; left > 0; --left) {
            String shown = Integer.toString(left);
            sequence.run(() -> message = shown).delay(1);
        }
        sequence.run(() -> phases.go(EDuelPhase.FIGHT)).start();
    }

    // Read at the tick after the hits: two tanks destroyed by the same tick are both seen
    private void fight(float seconds) {
        if (tanks[0].isDestroyed() || tanks[1].isDestroyed())
            phases.go(EDuelPhase.RESULT);
    }

    private void removeShells() {
        for (Entity shell : world.all(DuelShell.class, new ArrayList<>()))
            shell.removeFromWorld();
    }

    private void finishRound() {
        message = "Draw";
        for (DuelTank tank : tanks) {
            if (tank.isDestroyed()) {
                explode(tank);
            } else {
                ++scores[tank.side()];
                message = "Player " + (tank.side() + 1) + " wins the round";
            }
        }
        phases.scheduler().after(RESULT_SECONDS, () -> phases.go(EDuelPhase.COUNTDOWN));
    }

    // At random over the tank and a little around it
    private void explode(DuelTank tank) {
        for (int i = 0; i < EXPLOSIONS; ++i) {
            float x = tank.centerX() + (effectsRandom.nextFloat() - 0.5f) * EXPLOSIONS_SIZE;
            float y = tank.centerY() + (effectsRandom.nextFloat() - 0.5f) * EXPLOSIONS_SIZE;
            phases.scheduler().after(i * EXPLOSIONS_SECONDS, () -> burst(x, y, EXPLOSION));
        }
    }

    void burst(float x, float y, EffectOptions options) {
        world.effect(bursts, CLIP, x, y, options);
    }

    void tankHit(int side) {
        hitListener.accept(side);
    }

    boolean isFighting() {
        return phases.is(EDuelPhase.FIGHT);
    }

    /** Called with the side of a tank (0 left, 1 right) each time it is hit. */
    public void setHitListener(IntConsumer listener) {
        hitListener = listener;
    }

    /** Before the first drawing of the world. */
    public void setPainter(IPainter painter) {
        this.painter = painter;
    }

    IPainter painter() {
        return painter;
    }

    public EntityWorld world() {
        return world;
    }

    /** The tank of a side: 0 left, 1 right. */
    public DuelTank tank(int side) {
        return tanks[side];
    }

    /** Rounds won by a side: 0 left, 1 right. */
    public int score(int side) {
        return scores[side];
    }

    /** What the players read in the middle of the screen, empty during the fight. */
    public String message() {
        return message;
    }

    /** The effects that play are freed with the entities. */
    @Override
    public void close() {
        world.clear();
        world.unregister();
    }
}
