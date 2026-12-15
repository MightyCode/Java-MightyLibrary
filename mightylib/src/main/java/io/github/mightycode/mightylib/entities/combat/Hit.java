package io.github.mightycode.mightylib.entities.combat;

import io.github.mightycode.mightylib.entities.Entity;

/**
 * A hit of a {@link Hitbox} on a {@link Hurtbox}, given to {@code onHit} of the target and {@code onHitLanded} of the
 * attacker. One object reused by its {@link EntityCombat}: valid during the call only, copy what must be kept.
 * Units of the world, y downward.
 */
public final class Hit {
    private Entity attacker;
    private Entity target;
    private Hitbox hitbox;
    private Hurtbox hurtbox;
    private float damage;
    private String attack = "";
    private float directionX;
    private float directionY;
    private float knockbackX;
    private float knockbackY;
    private float contactX;
    private float contactY;

    Hit() {}

    /** The entity of the hitbox; {@code null} for a hit simulated by a command (no attacker). */
    public Entity attacker() {
        return attacker;
    }

    /** The entity hit. */
    public Entity target() {
        return target;
    }

    /** The hitbox that hit; {@code null} for a simulated hit. */
    public Hitbox hitbox() {
        return hitbox;
    }

    /** The hurtbox hit. */
    public Hurtbox hurtbox() {
        return hurtbox;
    }

    /** The damage of the attack: a number whose meaning the game gives (the engine keeps no health). */
    public float damage() {
        return damage;
    }

    /** The interned name of the attack ({@link Hitbox#setAttack}), empty for none. */
    public String attack() {
        return attack;
    }

    /**
     * The direction of the hit, of length 1 (or 0, 0): the one of the hitbox when given, else toward the side of
     * the target from the center of the attacker (right when they are aligned).
     */
    public float directionX() {
        return directionX;
    }

    /** See {@link #directionX()}. */
    public float directionY() {
        return directionY;
    }

    /**
     * The velocity of the knockback in units per second (y downward: the lift is negative), already set on the body of
     * the {@code ArcadeBodyComponent} of the target when it has one; 0, 0 for a target that is not moved (scale 0, no
     * force). A target moved by the game reads it.
     */
    public float knockbackX() {
        return knockbackX;
    }

    /** See {@link #knockbackX()}. */
    public float knockbackY() {
        return knockbackY;
    }

    /** The center of the overlap of the two boxes (units): where a spark goes. */
    public float contactX() {
        return contactX;
    }

    /** See {@link #contactX()}. */
    public float contactY() {
        return contactY;
    }

    @Override
    public String toString() {
        return "Hit " + (attacker == null ? "simulated" : attacker.toString()) + " -> " + target + ", damage " + damage
                + (attack.isEmpty() ? "" : ", attack " + attack) + ", direction " + directionX + ", " + directionY;
    }

    void set(Entity attacker, Entity target, Hitbox hitbox, Hurtbox hurtbox, float damage, String attack,
             float directionX, float directionY) {
        this.attacker = attacker;
        this.target = target;
        this.hitbox = hitbox;
        this.hurtbox = hurtbox;
        this.damage = damage;
        this.attack = attack;
        this.directionX = directionX;
        this.directionY = directionY;
    }

    void setKnockback(float x, float y) {
        knockbackX = x;
        knockbackY = y;
    }

    void setContact(float x, float y) {
        contactX = x;
        contactY = y;
    }

    // Forgets the entities after the calls
    void clear() {
        attacker = null;
        target = null;
        hitbox = null;
        hurtbox = null;
        attack = "";
    }
}
