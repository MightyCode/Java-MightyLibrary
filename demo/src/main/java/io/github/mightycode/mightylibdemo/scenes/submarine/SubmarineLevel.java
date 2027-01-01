package io.github.mightycode.mightylibdemo.scenes.submarine;

import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.scheduling.Phases;
import io.github.mightycode.mightylibdemo.main.ActionId;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * A dive of Submarine2D without GL: a view that moves on by itself for a minute and a half, through open water, a cave
 * and the place of a large enemy; a submarine that the player moves in the view, and whose torpedoes dig the rock. Three
 * lives, a score. The same draws and the same inputs give the same dive. It knows neither the devices nor what is
 * drawn. Moved by its phases, moved by their owner: the scene, a test. In units: a tile, {@link #PPU} virtual pixels;
 * x goes right and y goes down from the top left corner of the view at the start. Main thread.
 */
public final class SubmarineLevel {
    public static final int PPU = SubmarineRock.TILE;
    /** Of the picture, in virtual pixels. */
    public static final int WIDTH = 480, HEIGHT = 270;
    /** Of the view when it is not moved back. */
    public static final float VIEW_WIDTH = WIDTH / (float) PPU, VIEW_HEIGHT = HEIGHT / (float) PPU;
    /** Of the view, in units per second: 41.6 virtual pixels, never a whole number of them by tick. */
    public static final float SPEED = 2.6f;
    /** The distance of the view where the cave begins, where the large enemy comes, and where the dive ends. */
    public static final float CAVE = 60, BOSS = 156, END = 234;
    public static final int LIVES = 3;

    static final float READY_SECONDS = 1.5f;
    private static final float BOSS_JOINED = BOSS + 4;
    private static final int BOSS_POINTS = 1000, POINTS_BY_UNIT = 10;
    // The view moves back from this distance on, over this one
    private static final float BACK_FROM = BOSS + 4, BACK_OVER = 8, FARTHEST_ZOOM = 0.75f;

    // The submarine in the view: its first place, its speed, half the sides of its box
    private static final float START_X = 6, START_Y = 8;
    private static final float SUB_SPEED = 7;
    private static final float SUB_X = 0.75f, SUB_Y = 0.35f;
    private static final float LEFT_LIMIT = 1.5f, RIGHT_LIMIT = 20, TOP_LIMIT = 0.75f, BOTTOM_LIMIT = 16;
    private static final float SAFE_SECONDS = 2;

    private static final float FIRE_EVERY = 0.35f;
    private static final float TORPEDO_SPEED = 12, TORPEDO_FALL = 4, TORPEDO_REACH = 0.2f;
    private static final float SPIT_EVERY = 1.5f, SPIT_SPEED = 6, SPIT_REACH = 0.2f;

    private final Phases<EDivePhase> phases;
    private final IInputs inputs;
    private final Random random;

    private SubmarineRock rock;
    private SubmarineBoss boss;
    private final List<SubmarineEnemy> enemies = new ArrayList<>();
    private final List<float[]> lamps = new ArrayList<>();
    private final List<SubmarineMover> torpedoes = new ArrayList<>();
    private final List<SubmarineMover> spits = new ArrayList<>();
    private final List<SubmarineBlast> blasts = new ArrayList<>();
    private int dives;

    // At the last tick and at the one before: a frame is drawn between them
    private float distance, previousDistance;
    private float subX, subY, previousSubX, previousSubY;
    private float safe;
    private float reload;
    private float spitting;
    private int lives;
    private int kills;
    private int explosions;

    /**
     * A dive in the phase READY, which starts by itself.
     *
     * @param phases moved by the caller
     * @param random draws the rock and the places of the enemies, once for each dive
     */
    public SubmarineLevel(Phases<EDivePhase> phases, IInputs inputs, Random random) {
        this.phases = phases;
        this.inputs = inputs;
        this.random = random;
        phases.phase(EDivePhase.READY)
                .onEnter(() -> phases.scheduler().after(READY_SECONDS, () -> phases.go(EDivePhase.DIVE)))
                .onUpdate(this::still);
        phases.phase(EDivePhase.DIVE).onUpdate(this::dive);
        phases.phase(EDivePhase.BOSS).onUpdate(this::dive);
        phases.phase(EDivePhase.RESULT).onUpdate(this::still);
        start();
    }

    /** Another dive, in another rock. */
    public void start() {
        if (rock != null)
            rock.unload();
        ++dives;
        rock = new SubmarineRock(random);
        boss = new SubmarineBoss(BOSS_JOINED);
        populate();
        torpedoes.clear();
        spits.clear();
        blasts.clear();
        distance = 0;
        subX = START_X;
        subY = START_Y;
        safe = 0;
        reload = 0;
        spitting = SPIT_EVERY;
        lives = LIVES;
        kills = 0;
        hold();
        phases.go(EDivePhase.READY);
    }

    // At even places, one after the other; none in a wall of the cave
    private void populate() {
        enemies.clear();
        lamps.clear();
        for (int x = 32; x < BOSS - 2; x += 4 + 2 * random.nextInt(2)) {
            boolean jellyfish = random.nextInt(5) < 2;
            boolean cave = x >= SubmarineRock.CAVE_LEFT - 2;
            // The ceiling of the open water is above the view
            int free = Math.max(3, rock.ceiling(x) + 2);
            int rows = cave ? rock.ground(x) - 1 - free : 10;
            int y = free + random.nextInt(rows);
            if (!SubmarineRock.isWall(x) && !SubmarineRock.isWall(x - 1))
                enemies.add(new SubmarineEnemy(jellyfish ? SubmarineEnemy.EKind.JELLYFISH : SubmarineEnemy.EKind.MINE,
                        x, y));
        }
        for (int x = SubmarineRock.CAVE_LEFT + 4; x < SubmarineRock.CAVE_RIGHT; x += 10) {
            if (!SubmarineRock.isWall(x))
                lamps.add(new float[]{x + 0.5f, rock.ceiling(x) + 0.5f});
        }
    }

    /**
     * Places the dive at this distance, everything at its place, nothing shot yet: for the tests and the measures. At an
     * even one, everything is on a whole virtual pixel. In a wall of the cave, the submarine goes through it first, as
     * after the loss of a life.
     */
    public void placeAt(float place) {
        start();
        distance = place;
        enemies.forEach(enemy -> {
            if (enemy.x() < place)
                enemy.die();
        });
        // In the middle of the cave, out of its rock
        int column = (int) (place + START_X);
        subY = (rock.ceiling(column) + rock.ground(column)) / 2;
        if (subY < TOP_LIMIT || rock.ceiling(column) < 0)
            subY = START_Y;
        if (rock.touches(place + subX, subY, SUB_X, SUB_Y))
            safe = SAFE_SECONDS;
        hold();
        phases.go(place < BOSS ? EDivePhase.DIVE : EDivePhase.BOSS);
    }

    /** Nothing moved during this tick (a pause): the next frames draw the last state. */
    public void hold() {
        previousDistance = distance;
        previousSubX = subX;
        previousSubY = subY;
        torpedoes.forEach(SubmarineMover::hold);
        spits.forEach(SubmarineMover::hold);
    }

    private void still(float seconds) {
        hold();
        fade(seconds);
        updateBlasts(seconds);
    }

    private void dive(float seconds) {
        hold();
        distance = Math.min(END, distance + SPEED * seconds);
        fade(seconds);
        steer(seconds);
        moveTorpedoes(seconds);
        if (phases.is(EDivePhase.BOSS))
            spit(seconds);
        moveSpits(seconds);
        updateBlasts(seconds);
        meet();
        // Shaken, the view shows a little more than its side
        rock.forgetBefore(viewMiddle() - viewHalfWidth() - 1);

        if (lives == 0 || distance >= END || !boss.isAlive())
            phases.go(EDivePhase.RESULT);
        else if (distance >= BOSS && phases.is(EDivePhase.DIVE))
            phases.go(EDivePhase.BOSS);
    }

    // What is seen of the last hits: it ends after the dive too
    private void fade(float seconds) {
        safe = Math.max(0, safe - seconds);
        boss.update(seconds);
    }

    private float viewMiddle() {
        return distance + VIEW_WIDTH / 2;
    }

    // Wider when it moves back
    private float viewHalfWidth() {
        return VIEW_WIDTH / 2 / zoom();
    }

    private void steer(float seconds) {
        float wayX = inputs.getValue(ActionId.SUBMARINE_RIGHT) - inputs.getValue(ActionId.SUBMARINE_LEFT);
        float wayY = inputs.getValue(ActionId.SUBMARINE_DOWN) - inputs.getValue(ActionId.SUBMARINE_UP);
        // Not faster in a diagonal
        float length = Math.max(1, (float) Math.hypot(wayX, wayY));
        subX = Math.max(LEFT_LIMIT, Math.min(RIGHT_LIMIT, subX + wayX / length * SUB_SPEED * seconds));
        subY = Math.max(TOP_LIMIT, Math.min(BOTTOM_LIMIT, subY + wayY / length * SUB_SPEED * seconds));

        reload = Math.max(0, reload - seconds);
        if (reload == 0 && inputs.getState(ActionId.SUBMARINE_FIRE)) {
            reload = FIRE_EVERY;
            // Turned by the move of the submarine, then by its own weight
            torpedoes.add(new SubmarineMover(distance + subX + SUB_X, subY + 0.1f, SPEED + TORPEDO_SPEED,
                    wayY / length * SUB_SPEED * 0.5f));
        }
    }

    private void moveTorpedoes(float seconds) {
        for (int i = torpedoes.size() - 1; i >= 0; --i) {
            SubmarineMover torpedo = torpedoes.get(i);
            torpedo.speedY += TORPEDO_FALL * seconds;
            torpedo.move(seconds);
            // Nothing is hit out of the view
            if (torpedo.x() > viewMiddle() + viewHalfWidth() || torpedo.y() > VIEW_HEIGHT + 3)
                torpedoes.remove(i);
            else if (explodes(torpedo.x(), torpedo.y()))
                torpedoes.remove(i);
        }
    }

    // What the torpedo meets there; the rock last, so that an enemy in front of it is hit
    private boolean explodes(float x, float y) {
        for (SubmarineEnemy enemy : enemies) {
            if (enemy.isAlive() && isNear(enemy, x, y, TORPEDO_REACH, TORPEDO_REACH)) {
                kill(enemy);
                return true;
            }
        }
        if (boss.touches(distance, x, y, TORPEDO_REACH, TORPEDO_REACH)) {
            boss.hit();
            explode(x, y);
            if (!boss.isAlive()) {
                kills += BOSS_POINTS;
                explode(boss.x(distance), boss.y(distance));
            }
            return true;
        }
        if (!rock.touches(x, y, TORPEDO_REACH, TORPEDO_REACH))
            return false;
        explode(x, y);
        return true;
    }

    private boolean isNear(SubmarineEnemy enemy, float x, float y, float halfWidth, float halfHeight) {
        return Math.abs(enemy.x() - x) < enemy.reach() + halfWidth
                && Math.abs(enemy.y(distance) - y) < enemy.reach() + halfHeight;
    }

    private void kill(SubmarineEnemy enemy) {
        enemy.die();
        kills += enemy.points();
        explode(enemy.x(), enemy.y(distance));
    }

    private void explode(float x, float y) {
        ++explosions;
        blasts.add(new SubmarineBlast(x, y));
        rock.dig(x, y);
    }

    private void updateBlasts(float seconds) {
        for (int i = blasts.size() - 1; i >= 0; --i) {
            blasts.get(i).update(seconds);
            if (blasts.get(i).isOver())
                blasts.remove(i);
        }
    }

    // Aimed at the submarine, in the view
    private void spit(float seconds) {
        if (!boss.isWithView(distance))
            return;
        spitting -= seconds;
        if (spitting > 0)
            return;
        spitting += SPIT_EVERY;
        float fromX = boss.x(distance) - SubmarineBoss.WIDTH / 2, fromY = boss.y(distance) + 0.5f;
        float wayX = distance + subX - fromX, wayY = subY - fromY;
        float length = Math.max(0.1f, (float) Math.hypot(wayX, wayY));
        spits.add(new SubmarineMover(fromX, fromY, SPEED + wayX / length * SPIT_SPEED, wayY / length * SPIT_SPEED));
    }

    private void moveSpits(float seconds) {
        for (int i = spits.size() - 1; i >= 0; --i) {
            SubmarineMover spit = spits.get(i);
            spit.move(seconds);
            boolean hits = safe == 0 && Math.abs(spit.x() - distance - subX) < SUB_X + SPIT_REACH
                    && Math.abs(spit.y() - subY) < SUB_Y + SPIT_REACH;
            if (hits)
                lose();
            if (hits || spit.x() < distance - 6)
                spits.remove(i);
        }
    }

    // What the submarine runs into. It goes through everything for a moment after it lost a life
    private void meet() {
        if (safe > 0)
            return;
        float x = distance + subX;
        for (SubmarineEnemy enemy : enemies) {
            if (enemy.isAlive() && isNear(enemy, x, subY, SUB_X, SUB_Y)) {
                kill(enemy);
                lose();
                return;
            }
        }
        if (rock.touches(x, subY, SUB_X, SUB_Y) || boss.touches(distance, x, subY, SUB_X, SUB_Y))
            lose();
    }

    private void lose() {
        --lives;
        safe = SAFE_SECONDS;
        ++explosions;
        blasts.add(new SubmarineBlast(distance + subX, subY));
    }

    public EDivePhase phase() {
        return phases.current();
    }

    /** Since the phase began, in seconds. */
    public double phaseSeconds() {
        return phases.elapsed();
    }

    /** The place of the left side of the view, not moved back: what the dive has gone by. */
    public float distance() {
        return distance;
    }

    /** The same between the last two ticks: 0 for the one before, 1 for the last one. */
    public float distance(float part) {
        return previousDistance + (distance - previousDistance) * part;
    }

    /** The center of the submarine in the view not moved back, between the last two ticks. */
    public float subX(float part) {
        return previousSubX + (subX - previousSubX) * part;
    }

    public float subY(float part) {
        return previousSubY + (subY - previousSubY) * part;
    }

    /** It goes through everything for a moment: the seconds left. */
    public float safeSeconds() {
        return safe;
    }

    /** What the view shows: 1, then less while it moves back in front of the large enemy. */
    public float zoom() {
        float part = Math.max(0, Math.min(1, (distance - BACK_FROM) / BACK_OVER));
        return 1 + (FARTHEST_ZOOM - 1) * part * part * (3 - 2 * part);
    }

    public int lives() {
        return lives;
    }

    public int score() {
        return kills + (int) distance * POINTS_BY_UNIT;
    }

    /** At the end of a dive: the enemy beaten, or left behind, with a life at least. */
    public boolean isWon() {
        return lives > 0 && phases.is(EDivePhase.RESULT);
    }

    /** Since the start of the first dive. */
    public int explosions() {
        return explosions;
    }

    /** The dives started: another number, another rock. */
    public int dives() {
        return dives;
    }

    public SubmarineRock rock() {
        return rock;
    }

    public SubmarineBoss boss() {
        return boss;
    }

    public List<SubmarineEnemy> enemies() {
        return Collections.unmodifiableList(enemies);
    }

    /** The center of each lamp under the rock of the cave: x, y. */
    public List<float[]> lamps() {
        return Collections.unmodifiableList(lamps);
    }

    public List<SubmarineMover> torpedoes() {
        return Collections.unmodifiableList(torpedoes);
    }

    /** What the large enemy spat. */
    public List<SubmarineMover> spits() {
        return Collections.unmodifiableList(spits);
    }

    public List<SubmarineBlast> blasts() {
        return Collections.unmodifiableList(blasts);
    }

    /** The whole state in a line, to compare two dives. */
    public String trace() {
        StringBuilder trace = new StringBuilder(160);
        trace.append(phase()).append(" at ").append(distance).append(" sub ").append(subX).append(' ').append(subY)
                .append(" lives ").append(lives).append(" score ").append(score())
                .append(" holes ").append(rock.zones().zones().size()).append(" boss ").append(boss.strengthPart());
        for (SubmarineMover torpedo : torpedoes)
            trace.append(" t ").append(torpedo.x()).append(' ').append(torpedo.y());
        for (SubmarineMover spit : spits)
            trace.append(" s ").append(spit.x()).append(' ').append(spit.y());
        return trace.toString();
    }

    public void unload() {
        rock.unload();
    }
}
