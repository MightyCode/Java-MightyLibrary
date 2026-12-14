package io.github.mightycode.mightylibdemo.scenes.combat;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.combat.Hit;
import io.github.mightycode.mightylib.entities.combat.Hitbox;
import io.github.mightycode.mightylib.entities.combat.Hurtbox;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;

/**
 * The player of Combat2D, written in Java: it runs and jumps, strikes in four directions with a hitbox fixed beside it
 * (activated for each strike: one hit per entity and per strike), takes the hits on its hurtbox (invincible one
 * second) and leaves its velocity to the knockback until it is over.
 */
public final class CombatPlayer extends Entity {
    public static final float WIDTH = 1, HEIGHT = 1.5f;
    // Units per second
    public static final float SPEED = 6, JUMP = 14;
    // The reach of a strike beyond the box, units, and how long its box stays, seconds
    public static final float REACH = 1.25f, STRIKE_TIME = 0.15f;

    private final ArcadeBodyComponent body;
    private final Hitbox hitbox;
    private final Hurtbox hurtbox;
    private final CombatInput input = new CombatInput();
    private float strikeLeft;
    private int hitsTaken;
    private int hitsLanded;
    private String lastTarget = "";
    private String lastAttacker = "";

    CombatPlayer(ArcadeWorld2D physics, float x, float y) {
        super("player");
        setBox(x, y, WIDTH, HEIGHT);
        body = add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        hurtbox = add(new Hurtbox()).setInvincibleTime(1);
        hitbox = add(new Hitbox(0, 0, 0, 0)).setAttack("slash").setKnockback(9, 5, 0.25f).deactivate();
    }

    /** The commands of the next step. */
    void command(CombatInput commands) {
        input.copy(commands);
    }

    @Override
    protected void update(float seconds) {
        ArcadeBody arcade = body.body();
        if (strikeLeft > 0) {
            strikeLeft -= seconds;
            if (strikeLeft <= 0)
                hitbox.deactivate();
        }
        if (input.strike != CombatInput.NONE && strikeLeft <= 0)
            strike(input.strike);
        // The knockback drives the body until its end
        if (hurtbox.knockbackRemaining() <= 0)
            arcade.setVelocityX(((input.right ? 1 : 0) - (input.left ? 1 : 0)) * SPEED);
        if (input.jump && arcade.isOnGround())
            arcade.setVelocityY(-JUMP);
    }

    // The box of the strike beside the player, toward its direction; a new activation
    private void strike(int direction) {
        switch (direction) {
            case CombatInput.UP:
                hitbox.setBox(-0.25f, -REACH, WIDTH + 0.5f, REACH).setDirection(0, -1);
                break;
            case CombatInput.DOWN:
                hitbox.setBox(-0.25f, HEIGHT, WIDTH + 0.5f, REACH).setDirection(0, 1);
                break;
            case CombatInput.LEFT:
                hitbox.setBox(-REACH, 0, REACH, HEIGHT).setDirection(-1, 0);
                break;
            default:
                hitbox.setBox(WIDTH, 0, REACH, HEIGHT).setDirection(1, 0);
                break;
        }
        hitbox.deactivate().activate();
        strikeLeft = STRIKE_TIME;
    }

    @Override
    protected void onHit(Hit hit) {
        ++hitsTaken;
        lastAttacker = hit.attacker() == null ? "simulated" : hit.attacker().name();
    }

    @Override
    protected void onHitLanded(Hit hit) {
        ++hitsLanded;
        lastTarget = hit.target().name();
    }

    public Hitbox hitbox() {
        return hitbox;
    }

    public Hurtbox hurtbox() {
        return hurtbox;
    }

    public ArcadeBody arcadeBody() {
        return body.body();
    }

    public int hitsTaken() {
        return hitsTaken;
    }

    public int hitsLanded() {
        return hitsLanded;
    }

    /** The name of the entity it hit last, empty before. */
    public String lastTarget() {
        return lastTarget;
    }

    /** The name of the entity that hit it last, empty before. */
    public String lastAttacker() {
        return lastAttacker;
    }
}
