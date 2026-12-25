package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.particles.EParticleSpace;
import io.github.mightycode.mightylib.graphics.particles.EWhenFull;
import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.graphics.particles.ParticleEmitter;
import io.github.mightycode.mightylib.graphics.particles.ParticleFrame2D;
import io.github.mightycode.mightylib.graphics.particles.ParticleOptions;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * Marks on a ground that scrolls: a print every half second under a walker that stays in the middle of the screen,
 * carried away by the ground, the oldest replaced by the new ones.
 */
public class MarksOnTheGround extends Scene {
    /** The most prints on the ground together. */
    public static final int PRINTS = 8;
    /** Units per second. */
    public static final float SCROLL = 60;

    private Particles2D particles;
    private ParticleEffectData print;
    private float untilPrint;

    // @start region=marks
    // The ground: the game moves it, the marks go with it
    private final ParticleFrame2D ground = new ParticleFrame2D();
    private final ParticleOptions onGround = new ParticleOptions().frame(ground);

    @Override
    public void launch(String[] args) {
        // A mark: a particle that never ends nor moves, placed on the ground, the oldest replaced when it is full
        ParticleEmitter mark = ParticleEmitter.builder().burst(1).infiniteLifetime().size(10)
                .color(new Color4f("#3A2E20C0")).space(EParticleSpace.FRAME)
                .capacity(PRINTS).whenFull(EWhenFull.REPLACE_OLDEST).build();
        print = new ParticleEffectData("print", ParticleEffect.of(mark));
        particles = new Particles2D("ground");
    }

    @Override
    public void update() {
        super.update();
        float seconds = GameTime.DeltaTime();
        ground.setPosition(ground.x() - SCROLL * seconds, 0);

        untilPrint -= seconds;
        if (untilPrint <= 0) {
            untilPrint += 0.5f;
            // Given in the world, where the walker is: the engine places it on the ground
            particles.burst(print, 640, 400, onGround);
        }
        particles.update();
    }
    // @end

    @Override
    public void display() {
        setVirtualScene();
        clear();
        // The marks first: the walker is drawn over them
        particles.display();
        super.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        if (particles != null)
            particles.unload();
    }

    public Particles2D particles() {
        return particles;
    }

    public ParticleFrame2D ground() {
        return ground;
    }
}
