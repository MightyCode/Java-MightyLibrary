package io.github.mightycode.mightylib.graphics.particles;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.StackedArcadeGrid;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The particles against the grid of the physics: a fast one never crosses a wall, the four collisions, the boxes of
 * a cell, the one-way cells from above and from below, a frame that moves, the follow-up of a particle that dies on
 * the ground.
 */
@ExtendWith(BareEngineExtension.class)
class ParticleGridTest {
    private static final float TICK = 1 / 60f;
    private static final float DOWN = (float) (Math.PI / 2);

    private Particles2D particles;
    // Cells of 16 pixels, 2 pixels per unit: a cell is 8 units wide; a floor on row 10 (y from 80 units)
    private ArrayArcadeGrid grid;

    @BeforeEach
    void setUp() {
        grid = new ArrayArcadeGrid(20, 20, 16).fill(0, 10, 20, 1, EArcadeCell.SOLID);
        particles = new Particles2D().setRandom(new Random(3)).setGrid(grid, 2);
    }

    private static ParticleEmitter.Builder falling(EParticleCollision collision) {
        return ParticleEmitter.builder().burst(1).lifetime(100).speed(100).direction(DOWN, DOWN).collision(collision);
    }

    private ParticleBuffer play(ParticleEmitter.Builder emitter, float x, float y, float seconds) {
        particles.burst(new ParticleEffectData("test", ParticleEffect.of(emitter.build())), x, y);
        ParticleBuffer buffer = particles.pools().get(0).buffer;
        for (int i = 0, ticks = Math.round(seconds / TICK); i < ticks; ++i)
            particles.update(TICK);
        return buffer;
    }

    @Test
    void theGridIsReadOnlyByTheEmittersThatCollide() {
        assertSame(grid, particles.grid());
        ParticleBuffer buffer = play(falling(EParticleCollision.NONE), 20, 0, 2);
        assertEquals(200, buffer.y(0), 0.5f);
        assertThrows(IllegalArgumentException.class, () -> particles.setGrid(grid, 0));
    }

    @Test
    void aFastParticleDoesNotCrossAWall() {
        // 5000 units per second: 83 units, more than ten cells, in one tick
        ParticleBuffer buffer = play(falling(EParticleCollision.STOP).speed(5000), 20, 0, 1);
        assertTrue(buffer.y(0) < 80 && buffer.y(0) > 79.5f, "stopped on the floor: " + buffer.y(0));
        assertEquals(0, buffer.velocityY(0));
        float y = buffer.y(0);
        // Stopped for good, whatever its gravity
        particles.update(TICK);
        assertEquals(y, buffer.y(0));
    }

    @Test
    void aStoppedParticleNoLongerFalls() {
        ParticleBuffer buffer = play(falling(EParticleCollision.STOP).gravity(0, 500).spin(3, 3), 20, 0, 3);
        assertTrue(buffer.y(0) < 80 && buffer.y(0) > 79.5f, "on the floor: " + buffer.y(0));
        assertEquals(0, buffer.spin(0));
        assertEquals(1, particles.aliveCount(), "until the end of its life");
    }

    @Test
    void aStoppedParticleStaysWithoutSpeedNorGrid() {
        ParticleBuffer buffer = play(falling(EParticleCollision.STOP).gravity(0, 500), 20, 0, 2);
        assertEquals(0, buffer.velocityY(0), "its gravity is not kept for later");
        float y = buffer.y(0);
        // The room changes: no grid for a while
        particles.setGrid(null, 2);
        for (int i = 0; i < 60; ++i)
            particles.update(TICK);
        assertEquals(y, buffer.y(0));
    }

    @Test
    void theParticlesThatDiedDuringAWarmUpAreGone() {
        // 0.8 second to fall: those born sooner died during the warm-up, long before now
        particles.stream(new ParticleEffectData("rain", ParticleEffect.builder()
                .emitter("drop", ParticleEmitter.builder().rate(10).regular().warmUp(4).lifetime(100).speed(100)
                        .direction(DOWN, DOWN).collision(EParticleCollision.DIE).then("splash"))
                .emitter("splash", ParticleEmitter.builder().burst(1).lifetime(100)).build()), 20, 0);
        assertEquals(8, particles.aliveCount(), 1);
        particles.update(TICK);
        assertTrue(Particles2DTestAccess.alive(particles, "splash") <= 1, "not all of them at once");
    }

    @Test
    void aParticleBouncesBackFromTheSideItTouches() {
        ParticleBuffer buffer = play(falling(EParticleCollision.BOUNCE).bounce(0.5f), 20, 60, 0.21f);
        assertEquals(-50, buffer.velocityY(0), 1e-3f);
        assertTrue(buffer.y(0) < 80);

        // Against a wall, the other axis is kept
        particles.clear();
        grid.fill(5, 0, 1, 10, EArcadeCell.SOLID);
        buffer = play(ParticleEmitter.builder().burst(1).lifetime(100).speed(100)
                .direction(0.3f, 0.3f).collision(EParticleCollision.BOUNCE).bounce(1), 20, 20, 0.5f);
        assertTrue(buffer.velocityX(0) < 0, "sent back by the wall");
        assertEquals(100 * (float) Math.sin(0.3), buffer.velocityY(0), 1e-3f);
        assertTrue(buffer.x(0) < 40);
    }

    @Test
    void aParticleThatDiesOnTheGroundStartsItsFollowUpThere() {
        particles.burst(new ParticleEffectData("rain", ParticleEffect.builder()
                .emitter("drop", falling(EParticleCollision.DIE).then("splash"))
                .emitter("splash", ParticleEmitter.builder().burst(3).lifetime(100)).build()), 20, 0);
        for (int i = 0; i < 60; ++i)
            particles.update(TICK);
        ParticlePool splash = particles.pools().stream().filter(pool -> pool.state.name.equals("splash"))
                .findFirst().orElseThrow();
        assertEquals(3, splash.buffer.count());
        assertEquals(3, particles.aliveCount(), "the drop ended");
        assertEquals(20, splash.buffer.x(0), 1e-3f);
        assertTrue(splash.buffer.y(0) < 80 && splash.buffer.y(0) > 79.5f, "on the floor: " + splash.buffer.y(0));
    }

    @Test
    void onlyTheBoxesOfACellStop() {
        // The floor of this column is its lower half only: from 88 units
        grid.setBoxes(2, 10, EArcadeCell.SOLID, 0, 8, 16, 8);
        ParticleBuffer buffer = play(falling(EParticleCollision.STOP), 20, 0, 2);
        assertTrue(buffer.y(0) > 83.5f && buffer.y(0) < 84, "inside the cell, above its box: " + buffer.y(0));
    }

    @Test
    void aOneWayCellStopsFromAboveOnly() {
        grid.fill(0, 5, 20, 1, EArcadeCell.ONE_WAY);
        ParticleBuffer buffer = play(falling(EParticleCollision.STOP), 20, 0, 2);
        assertTrue(buffer.y(0) < 40 && buffer.y(0) > 39.5f, "on the one-way cell: " + buffer.y(0));

        // From below, and from the side: crossed
        particles.clear();
        buffer = play(falling(EParticleCollision.STOP).direction(-DOWN, -DOWN), 20, 70, 0.5f);
        assertEquals(20, buffer.y(0), 0.5f);
        particles.clear();
        buffer = play(falling(EParticleCollision.STOP).direction(0, 0), 0, 44, 1);
        assertEquals(100, buffer.x(0), 0.5f);
    }

    @Test
    void aPlankBesideASolidBoxInACell() {
        // The column 2 (16 to 24 units): solid on its left half from 40 units, a plank over the whole cell
        ArrayArcadeGrid planks = new ArrayArcadeGrid(20, 20, 16).fill(0, 5, 20, 1, EArcadeCell.ONE_WAY);
        grid.setBoxes(2, 5, EArcadeCell.SOLID, 0, 0, 8, 16);
        particles.setGrid(new StackedArcadeGrid(grid, planks), 2);
        ParticleBuffer buffer = play(falling(EParticleCollision.STOP), 22, 0, 2);
        assertTrue(buffer.y(0) < 40 && buffer.y(0) > 39.5f, "on the plank: " + buffer.y(0));

        // From below: the plank crossed, the solid half not
        particles.clear();
        buffer = play(falling(EParticleCollision.STOP).direction(-DOWN, -DOWN), 22, 70, 0.5f);
        assertEquals(20, buffer.y(0), 0.5f);
        particles.clear();
        buffer = play(falling(EParticleCollision.STOP).direction(-DOWN, -DOWN), 18, 70, 0.5f);
        assertTrue(buffer.y(0) >= 48 && buffer.y(0) < 48.5f, "under the solid box: " + buffer.y(0));
    }

    @Test
    void theParticlesOfAFrameCollideWhereTheyAreDrawn() {
        // The frame is 40 units lower: the floor is met 40 units sooner in the frame
        ParticleFrame2D frame = new ParticleFrame2D().setPosition(0, 40);
        particles.burst(new ParticleEffectData("test", ParticleEffect.of(falling(EParticleCollision.STOP)
                .space(EParticleSpace.FRAME).build())), 20, 40, new ParticleOptions().frame(frame));
        ParticleBuffer buffer = particles.pools().get(0).buffer;
        assertEquals(0, buffer.y(0));
        for (int i = 0; i < 60; ++i)
            particles.update(TICK);
        assertTrue(buffer.y(0) < 40 && buffer.y(0) > 39.5f, "40 units above the floor of the world: " + buffer.y(0));
    }

    @Test
    void aParticleBornDuringAStepCollidesToo() {
        ParticleStream stream = particles.stream(new ParticleEffectData("test", ParticleEffect.of(
                ParticleEmitter.builder().rate(1).regular().lifetime(100).speed(5000).direction(DOWN, DOWN)
                        .collision(EParticleCollision.STOP).build())), 20, 0);
        particles.update(0.5f);
        particles.update(1);
        assertEquals(1, particles.aliveCount());
        ParticleBuffer buffer = particles.pools().get(0).buffer;
        assertTrue(buffer.y(0) < 80 && buffer.y(0) > 70, "stopped above the floor: " + buffer.y(0));
        stream.close();
    }
}
