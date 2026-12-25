package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.particles.EParticleSpace;
import io.github.mightycode.mightylib.graphics.particles.EWhenFull;
import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.graphics.particles.ParticleEmitter;
import io.github.mightycode.mightylib.graphics.particles.ParticleFrame2D;
import io.github.mightycode.mightylib.graphics.particles.ParticleOptions;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.Scroll2D;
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
    // What the marks are placed on: the scroll of the ground moves it
    private final ParticleFrame2D marks = new ParticleFrame2D();
    private final ParticleOptions onGround = new ParticleOptions().frame(marks);
    private Scroll2D ground;

    @Override
    public void launch(String[] args) {
        ground = new Scroll2D().setSpeed(-SCROLL, 0).drive(marks);
        addUpdatable(ground);

        // A mark: a particle that never ends nor moves, placed on the ground, the oldest replaced when it is full
        ParticleEmitter mark = ParticleEmitter.builder().burst(1).infiniteLifetime().size(10)
                .color(new Color4f("#3A2E20C0")).space(EParticleSpace.FRAME)
                .capacity(PRINTS).whenFull(EWhenFull.REPLACE_OLDEST).build();
        print = new ParticleEffectData("print", ParticleEffect.of(mark));
        particles = new Particles2D("ground");
    }

    @Override
    public void update() {
        // The ground moves here, before the particles
        super.update();

        untilPrint -= GameTime.DeltaTime();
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

    public Scroll2D ground() {
        return ground;
    }
}
