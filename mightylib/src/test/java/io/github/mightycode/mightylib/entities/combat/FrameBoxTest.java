package io.github.mightycode.mightylib.entities.combat;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.entities.combat.EntityCombatTest.TICK;
import static org.junit.jupiter.api.Assertions.*;

// The boxes of the frames: present while the frame has them, a box that appears or a clip launched starts a new
// activation, the direction flipped with the frames (frames given by the test: an AnimationComponent needs GL)
class FrameBoxTest {
    // The frames of one entity, moved by the test: a box relative to the entity, or none
    private static final class Frames implements BoxSource.IFrames {
        boolean hasBox = true;
        float x;
        float y;
        float width = 8;
        float height = 8;
        Object clip = "idle";
        int frame;
        boolean flipX;

        @Override
        public boolean box(Entity entity, String name, Vector4f out) {
            if (!hasBox)
                return false;
            out.set(entity.x() + x, entity.y() + y, width, height);
            return true;
        }

        @Override
        public Object clip(Entity entity) {
            return clip;
        }

        @Override
        public int frame(Entity entity) {
            return frame;
        }

        @Override
        public boolean flipX(Entity entity) {
            return flipX;
        }
    }

    private final EntityWorld world = new EntityWorld();
    private final Frames frames = new Frames();
    private Fighter attacker;
    private Hitbox hitbox;
    private Fighter target;

    // An attacker whose frame box "hit" covers the 8 units at its right, a target there
    private void fight() {
        frames.x = 8;
        attacker = new Fighter("attacker", null);
        attacker.setBox(0, 0, 8, 8);
        hitbox = attacker.add(new Hitbox().setFrameBox("hit"));
        hitbox.setFrames(frames);
        target = new Fighter("target", null);
        target.setBox(10, 0, 8, 8);
        target.add(new Hurtbox());
        world.add(attacker);
        world.add(target);
    }

    @Test
    void aBoxThatAppearsAgainHitsAgain() {
        fight();
        assertEquals("hit", hitbox.frameBox());
        frames.hasBox = false;
        world.update(TICK);
        assertEquals(0, target.received, "no box in this frame");

        frames.hasBox = true;
        frames.frame = 1;
        world.update(TICK);
        frames.frame = 2;
        world.update(TICK);
        assertEquals(1, target.received, "once while the box stays");

        frames.hasBox = false;
        frames.frame = 3;
        world.update(TICK);
        frames.hasBox = true;
        frames.frame = 4;
        world.update(TICK);
        assertEquals(2, target.received, "the box appeared again");
    }

    @Test
    void aClipLaunchedStartsANewActivation() {
        fight();
        frames.clip = "attack";
        frames.frame = 2;
        world.update(TICK);
        world.update(TICK);
        assertEquals(1, target.received);

        // The same clip again: its frame goes back
        frames.frame = 0;
        world.update(TICK);
        assertEquals(2, target.received);

        // Another clip, the box still there
        frames.clip = "attack2";
        frames.frame = 1;
        world.update(TICK);
        assertEquals(3, target.received);
        frames.frame = 2;
        world.update(TICK);
        assertEquals(3, target.received);
    }

    @Test
    void eachTurnOfAClipInALoopIsANewActivation() {
        fight();
        frames.clip = "spin";
        for (int frame = 0; frame < 3; ++frame) {
            frames.frame = frame;
            world.update(TICK);
        }
        assertEquals(1, target.received);

        // The loop starts again at its first frame: a new blow
        for (int frame = 0; frame < 3; ++frame) {
            frames.frame = frame;
            world.update(TICK);
        }
        assertEquals(2, target.received);
    }

    @Test
    void theDirectionOfABoxOfTheFramesIsFlippedWithThem() {
        fight();
        hitbox.setDirection(1, -1);
        frames.flipX = true;
        world.update(TICK);
        assertEquals(1, target.received);
        assertEquals(-Math.sqrt(0.5), target.directionX, 1e-6);
        assertEquals(-Math.sqrt(0.5), target.directionY, 1e-6, "only x is flipped");
        assertEquals(Math.sqrt(0.5), hitbox.directionX(), 1e-6, "the hitbox keeps its own");
    }

    @Test
    void aHurtboxOfTheFramesIsHitOnlyWhileThere() {
        Fighter attacker = new Fighter("attacker", null);
        attacker.setBox(0, 0, 8, 8);
        attacker.add(new Hitbox(8, 0, 8, 8)).setRepeat(true);
        target = new Fighter("target", null);
        target.setBox(10, 0, 8, 8);
        Hurtbox hurtbox = target.add(new Hurtbox().setFrameBox("hurt"));
        hurtbox.setFrames(frames);
        world.add(attacker);
        world.add(target);

        frames.hasBox = false;
        world.update(TICK);
        assertEquals(0, target.received);
        frames.hasBox = true;
        world.update(TICK);
        assertEquals(1, target.received);
        // Moved out of the hitbox with the frame
        frames.x = 40;
        world.update(TICK);
        assertEquals(1, target.received);
    }

    @Test
    void withoutAnimationABoxOfTheFramesIsAbsent() {
        Fighter attacker = new Fighter("attacker", null);
        attacker.setBox(0, 0, 8, 8);
        attacker.add(new Hitbox().setFrameBox("hit"));
        Fighter target = new Fighter("target", null);
        target.setBox(4, 0, 8, 8);
        target.add(new Hurtbox());
        world.add(attacker);
        world.add(target);

        world.update(TICK);
        assertEquals(0, target.received);
        assertThrows(IllegalArgumentException.class, () -> new Hitbox().setFrameBox(""));
        assertNull(new Hurtbox(0, 0, 1, 1).frameBox());
    }
}
