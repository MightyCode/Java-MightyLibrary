package io.github.mightycode.mightylib.entities;

// Moves a one-shot effect at a constant velocity, units per second of the clock of its world (EffectOptions.velocity)
final class EffectDrift extends EntityComponent {
    private final float velocityX;
    private final float velocityY;

    EffectDrift(float velocityX, float velocityY) {
        this.velocityX = velocityX;
        this.velocityY = velocityY;
    }

    @Override
    protected void update(float seconds) {
        entity().moveBy(velocityX * seconds, velocityY * seconds);
    }
}
