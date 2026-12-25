package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.particles.ParticleFrame2D;

// Moves a one-shot effect: at a constant velocity, units per second of the clock of its world (EffectOptions.velocity),
// and with a frame (EffectOptions.frame), from where this frame was when the effect was made
final class EffectDrift extends EntityComponent {
    private final float velocityX;
    private final float velocityY;
    // Null for none
    private final ParticleFrame2D frame;
    private float frameX;
    private float frameY;
    private int jumps;

    EffectDrift(float velocityX, float velocityY, ParticleFrame2D frame) {
        this.velocityX = velocityX;
        this.velocityY = velocityY;
        this.frame = frame;
        if (frame != null)
            readFrame();
    }

    @Override
    protected void update(float seconds) {
        float x = velocityX * seconds;
        float y = velocityY * seconds;
        boolean jumped = false;
        if (frame != null) {
            x += frame.x() - frameX;
            y += frame.y() - frameY;
            jumped = frame.jumps() != jumps;
            readFrame();
        }
        if (x != 0 || y != 0)
            entity().moveBy(x, y);
        // The frame jumped: drawn there at once, like its particles
        if (jumped)
            entity().resetInterpolation();
    }

    private void readFrame() {
        frameX = frame.x();
        frameY = frame.y();
        jumps = frame.jumps();
    }
}
