package io.github.mightycode.mightylibdemo.scenes.throwing;

import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.scheduling.Phases;
import io.github.mightycode.mightylibdemo.main.ActionId;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.IntFunction;

/**
 * The throwing contest of Throw2D without GL: one to four players throw {@link #ROUNDS} times each, one after the
 * other, in a wind drawn for each turn, over a ground of bumps drawn for each game; the best throw counts. It is given
 * the inputs of the player whose turn it is and its random draws: the same draws and the same inputs give the same
 * game. The strength comes from its owner while {@link #isCharging}. It knows neither the devices nor the sounds nor
 * what scrolls. Everything moves with its phases, moved by their owner: the scene, a test. Units: x goes right from the
 * thrower, height goes up from the flat ground. Main thread.
 */
public final class ThrowLevel {
    public static final int MAX_PLAYERS = 4;
    public static final int ROUNDS = 3;
    /** The strongest wind, in units per second squared for the light projectile, towards both sides. */
    public static final float MAX_WIND = 6;
    /** The side of a step of the ground, and its highest bump. */
    public static final float BUMP_WIDTH = 2, MAX_BUMP = 1.5f;
    static final float LANDED_SECONDS = 2;

    // Farther than the best throw in the best wind; flat around the thrower
    private static final int BUMPS = 50, FLAT_BUMPS = 2;
    private static final float START_HEIGHT = 1.5f;
    private static final float GRAVITY = 20;
    // At 45 degrees. The heavy one goes less far without wind, and the wind hardly moves it
    private static final float LIGHT_SPEED = 30, HEAVY_SPEED = 27;
    private static final float HEAVY_WIND = 0.25f;
    private static final float SLOWEST = 0.1f;
    private static final float DIAGONAL = (float) Math.sqrt(0.5);

    private static final class Player {
        private boolean heavyLeft = true;
        private float best;
        private final List<Float> distances = new ArrayList<>();
    }

    private final Phases<EThrowPhase> phases;
    private final IntFunction<IInputs> inputsOf;
    private final Random winds;
    private final Random bumps;

    private final float[] ground = new float[BUMPS];
    private final List<Player> players = new ArrayList<>();
    private int turn;
    private IInputs inputs;
    private float wind;

    private boolean heavy;
    private boolean charging;
    private float strength;

    private float x, height;
    private float speedX, speedY;

    private float record;
    private boolean newRecord;
    private boolean passed;

    /**
     * The contest in the phase MENU, until {@link #start}.
     *
     * @param phases   moved by the caller
     * @param inputsOf the inputs of a player, asked at the start of each of their turns
     * @param winds    draws the wind of each turn
     * @param bumps    draws the ground of each game, apart so that neither changes the other
     */
    public ThrowLevel(Phases<EThrowPhase> phases, IntFunction<IInputs> inputsOf, Random winds, Random bumps) {
        this.phases = phases;
        this.inputsOf = inputsOf;
        this.winds = winds;
        this.bumps = bumps;

        phases.phase(EThrowPhase.CHOICE)
                .onEnter(this::beginTurn);
        phases.phase(EThrowPhase.AIM)
                .onUpdate(seconds -> aim())
                .onExit(() -> charging = false);
        phases.phase(EThrowPhase.FLIGHT)
                .onUpdate(seconds -> fly());
        phases.phase(EThrowPhase.LANDED)
                .onEnter(() -> phases.scheduler().after(LANDED_SECONDS, this::endTurn));
        phases.go(EThrowPhase.MENU);
    }

    /** A new game, from the menu or from the result: the ground is drawn, then the first turn begins. */
    public void start(int count) {
        if (count < 1 || count > MAX_PLAYERS)
            throw new IllegalArgumentException("From 1 to " + MAX_PLAYERS + " players, not " + count);
        players.clear();
        for (int i = 0; i < count; ++i)
            players.add(new Player());
        for (int i = 0; i < BUMPS; ++i)
            ground[i] = i < FLAT_BUMPS ? 0 : bumps.nextFloat() * MAX_BUMP;
        turn = 0;
        record = 0;
        phases.go(EThrowPhase.CHOICE);
    }

    /** Leaves the game for the menu, at any time. */
    public void toMenu() {
        phases.go(EThrowPhase.MENU);
    }

    private void beginTurn() {
        wind = (winds.nextFloat() * 2 - 1) * MAX_WIND;
        inputs = inputsOf.apply(player());
        heavy = false;
        strength = 0;
        x = 0;
        height = START_HEIGHT;
        speedX = 0;
        speedY = 0;
        newRecord = false;
        passed = false;
    }

    /** The projectile of this turn, in the phase CHOICE; the heavy one serves once per player. */
    public void choose(boolean heavyOne) {
        if (!phases.is(EThrowPhase.CHOICE) || heavyOne && !heavyLeft(player()))
            return;
        heavy = heavyOne;
        phases.go(EThrowPhase.AIM);
    }

    // The press that begins the charge is one of this phase: the key that chose the projectile can still be held
    private void aim() {
        if (!charging) {
            if (inputs.inputPressed(ActionId.THROW)) {
                charging = true;
                strength = 0;
            }
        } else if (inputs.inputReleased(ActionId.THROW)) {
            launch();
        } else if (!inputs.getState(ActionId.THROW)) {
            // Neither held nor released: the device was taken away
            cancelCharge();
        }
    }

    /** Whether the player holds the throw: the owner gives the strength at each tick meanwhile. */
    public boolean isCharging() {
        return charging;
    }

    /** From 0 to 1; the last one given before the release is the one of the throw. Nothing out of a charge. */
    public void setStrength(float strength) {
        if (charging)
            this.strength = Math.max(0, Math.min(1, strength));
    }

    /** Forgets the charge: the throw has to be pressed again. */
    public void cancelCharge() {
        charging = false;
        strength = 0;
    }

    private void launch() {
        if (heavy)
            players.get(player()).heavyLeft = false;
        float speed = (heavy ? HEAVY_SPEED : LIGHT_SPEED) * Math.max(SLOWEST, strength) * DIAGONAL;
        speedX = speed;
        speedY = speed;
        phases.go(EThrowPhase.FLIGHT);
    }

    // By a fixed step at the pace of the game, whatever a tick really lasted: the steps of what scrolls (Scroll2D)
    private void fly() {
        GameTime time = Engine.current().time();
        float seconds = time.fixedDeltaTime() * (float) time.ticksMoved(time.game());
        speedX += (heavy ? wind * HEAVY_WIND : wind) * seconds;
        speedY -= GRAVITY * seconds;
        x += speedX * seconds;
        height += speedY * seconds;
        if (height <= ground(x)) {
            height = ground(x);
            // What is shown is what is ranked: two throws written the same are equal
            land(Math.max(0, Math.round(x * 10) / 10f));
        }
    }

    private void land(float distance) {
        Player player = players.get(player());
        player.distances.add(distance);
        player.best = Math.max(player.best, distance);
        newRecord = distance > record;
        record = Math.max(record, distance);
        speedX = 0;
        speedY = 0;
        phases.go(EThrowPhase.LANDED);
    }

    /** The player does not throw this turn, which counts for a distance of 0; in the phases CHOICE and AIM. */
    public void pass() {
        if (!phases.is(EThrowPhase.CHOICE) && !phases.is(EThrowPhase.AIM))
            return;
        passed = true;
        land(0);
    }

    private void endTurn() {
        ++turn;
        phases.go(turn < players.size() * ROUNDS ? EThrowPhase.CHOICE : EThrowPhase.RESULT);
    }

    public EThrowPhase phase() {
        return phases.current();
    }

    public int playerCount() {
        return players.size();
    }

    /** The player whose turn it is, from 0; the first one out of a game. */
    public int player() {
        return players.isEmpty() ? 0 : turn % players.size();
    }

    /** The round of this turn, from 0; {@link #ROUNDS} once the game is over. */
    public int round() {
        return players.isEmpty() ? 0 : turn / players.size();
    }

    /** From -{@link #MAX_WIND} to {@link #MAX_WIND}, positive to the right. */
    public float wind() {
        return wind;
    }

    /** The height of the ground there. */
    public float ground(float x) {
        int bump = (int) Math.floor(x / BUMP_WIDTH);
        return ground[Math.max(0, Math.min(BUMPS - 1, bump))];
    }

    public boolean isHeavy() {
        return heavy;
    }

    /** Whether this player still has their heavy projectile. */
    public boolean heavyLeft(int player) {
        return players.get(player).heavyLeft;
    }

    /** The strength given last, from 0 to 1. */
    public float strength() {
        return strength;
    }

    /** Of the projectile, from the thrower. */
    public float x() {
        return x;
    }

    /** Of the projectile, from the flat ground. */
    public float height() {
        return height;
    }

    /** Of the projectile, in units per second: 0 out of the flight. */
    public float speedX() {
        return speedX;
    }

    /** The throws of this player so far. */
    public List<Float> distances(int player) {
        return List.copyOf(players.get(player).distances);
    }

    /** The best throw of this player so far, 0 before the first one. */
    public float best(int player) {
        return players.get(player).best;
    }

    /** The best throw of the game so far. */
    public float record() {
        return record;
    }

    /** Whether the throw that has just landed is the best one of the game. */
    public boolean isNewRecord() {
        return newRecord;
    }

    /** Whether this turn ended without a throw. */
    public boolean isPassed() {
        return passed;
    }

    /** The players from the best to the last; equal ones in their order. */
    public List<Integer> ranking() {
        List<Integer> ranking = new ArrayList<>();
        for (int player = 0; player < players.size(); ++player)
            ranking.add(player);
        ranking.sort((a, b) -> Float.compare(best(b), best(a)));
        return ranking;
    }

    /** The place of this player, from 1: the same one for equal throws. */
    public int place(int player) {
        int place = 1;
        for (Player other : players) {
            if (other.best > best(player))
                ++place;
        }
        return place;
    }

    /** The state that decides the game, in one line: two games are the same when their traces are, tick after tick. */
    public String trace() {
        StringBuilder trace = new StringBuilder(128);
        trace.append(phase()).append(" turn ").append(turn).append(" player ").append(player())
                .append(" wind ").append(wind).append(heavy ? " heavy" : " light")
                .append(charging ? " charging " : " strength ").append(strength)
                .append(" at ").append(x).append(' ').append(height);
        for (Player player : players)
            trace.append(' ').append(player.distances);
        return trace.toString();
    }
}
