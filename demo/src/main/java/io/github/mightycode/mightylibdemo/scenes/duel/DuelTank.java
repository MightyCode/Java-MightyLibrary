package io.github.mightycode.mightylibdemo.scenes.duel;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.combat.Hit;
import io.github.mightycode.mightylib.entities.combat.Hurtbox;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.scheduling.Cooldown;
import io.github.mightycode.mightylibdemo.main.ActionId;

/**
 * A tank of the duel, driven by the inputs it is given, whoever plays with them: it moves in its half of the field and
 * shoots straight at the other half while the fire is held, during the fight only.
 */
public final class DuelTank extends Entity {
    static final float SIZE = 2;
    public static final int LIVES = 3;
    static final float RELOAD_SECONDS = 0.6f;
    // Units per second
    private static final float SPEED = 9;

    private final DuelLevel level;
    private final int side;
    private final IInputs inputs;
    private final int target;
    // The left of the half it stays in
    private final float left;
    private final Cooldown reload = new Cooldown(RELOAD_SECONDS);
    private int lives = LIVES;

    // side: 0 on the left, 1 on the right; category: its own, target: the one of the tank it shoots at
    DuelTank(DuelLevel level, int side, IInputs inputs, int category, int target) {
        super("tank " + (side + 1));
        this.level = level;
        this.side = side;
        this.inputs = inputs;
        this.target = target;
        left = side * DuelLevel.WIDTH / 2;
        setSize(SIZE, SIZE);
        add(new Hurtbox().setCategories(category));
        // In the middle of the field until the first round
        prepare(DuelLevel.TOP + (DuelLevel.HEIGHT - DuelLevel.TOP - SIZE) / 2);
    }

    // Ready for a round: its top at y, between the sides of its half, every life, the gun loaded
    void prepare(float y) {
        setPosition(left + (DuelLevel.WIDTH / 2 - SIZE) / 2, y);
        lives = LIVES;
        reload.reset();
    }

    @Override
    protected void update(float seconds) {
        if (!level.isFighting())
            return;

        float x = inputs.getValue(ActionId.DUEL_RIGHT) - inputs.getValue(ActionId.DUEL_LEFT);
        float y = inputs.getValue(ActionId.DUEL_DOWN) - inputs.getValue(ActionId.DUEL_UP);
        // Not faster in diagonal
        float step = SPEED * seconds / Math.max(1, (float) Math.hypot(x, y));
        setPosition(clamp(x() + x * step, left, left + DuelLevel.WIDTH / 2 - SIZE),
                clamp(y() + y * step, DuelLevel.TOP, DuelLevel.HEIGHT - SIZE));

        if (inputs.getState(ActionId.DUEL_FIRE) && reload.tryUse())
            world().add(new DuelShell(level, centerX() + direction() * SIZE / 2, centerY(), direction(), target));
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    @Override
    protected void onHit(Hit hit) {
        --lives;
        level.tankHit(side);
    }

    @Override
    protected void draw() {
        level.painter().tank(this);
    }

    /** 0 for the tank on the left, 1 on the right. */
    public int side() {
        return side;
    }

    /** Where it shoots: 1 to the right, -1 to the left. */
    public int direction() {
        return side == 0 ? 1 : -1;
    }

    public int lives() {
        return lives;
    }

    public boolean isDestroyed() {
        return lives <= 0;
    }

    // The part of the reload already passed, 1 when the gun is loaded
    float reload() {
        return reload.progress();
    }
}
