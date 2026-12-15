package io.github.mightycode.mightylib.entities.combat;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;

import java.util.List;

// An entity of the tests of the combat: writes its hits to a shared log (null: counts them only) and keeps the last
// one it received
class Fighter extends Entity {
    private final List<String> log;
    int received;
    int landed;
    float damage;
    String attack;
    Entity attacker;
    Hurtbox hurtbox;
    float directionX;
    float directionY;
    float knockbackX;
    float knockbackY;
    float contactX;
    float contactY;
    // The velocity of its body seen in onHit (the knockback is set before)
    float velocityX = Float.NaN;
    float velocityY = Float.NaN;
    // Runs in onHit, after the record
    Runnable onHit;
    Runnable onHitLanded;

    Fighter(String name, List<String> log) {
        super(name);
        this.log = log;
    }

    @Override
    protected void onHit(Hit hit) {
        ++received;
        damage = hit.damage();
        attack = hit.attack();
        attacker = hit.attacker();
        hurtbox = hit.hurtbox();
        directionX = hit.directionX();
        directionY = hit.directionY();
        knockbackX = hit.knockbackX();
        knockbackY = hit.knockbackY();
        contactX = hit.contactX();
        contactY = hit.contactY();
        ArcadeBodyComponent body = component(ArcadeBodyComponent.class);
        if (body != null && body.body() != null) {
            velocityX = body.body().velocityX();
            velocityY = body.body().velocityY();
        }
        if (log != null)
            log.add(name() + " hit by " + (hit.attacker() == null ? "-" : hit.attacker().name()));
        if (onHit != null)
            onHit.run();
    }

    @Override
    protected void onHitLanded(Hit hit) {
        ++landed;
        if (log != null)
            log.add(name() + " landed on " + hit.target().name());
        if (onHitLanded != null)
            onHitLanded.run();
    }
}
