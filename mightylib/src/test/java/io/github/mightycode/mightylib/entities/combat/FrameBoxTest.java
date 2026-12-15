package io.github.mightycode.mightylib.entities.combat;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.animation.AnimationResources;
import io.github.mightycode.mightylib.resources.animation.Animator;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static io.github.mightycode.mightylib.entities.combat.EntityCombatTest.TICK;
import static org.junit.jupiter.api.Assertions.*;

// The boxes of the frames: present while the frame has them, a box that appears or a clip launched starts a new
// activation, the direction flipped with the frames (frames given by the test); the frames of a real animation played
// without renderer
// A bare engine: the animations read their resources from the engine of the thread
@ExtendWith(BareEngineExtension.class)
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

    // An attacker with an AnimationComponent without renderer (BoxSource.ANIMATION): its box "hit" covers the 8 units
    // at the right of its corner, at its left once mirrored
    private Fighter animatedAttacker(AnimationResources resources, float x, boolean flipX) {
        Animator animator = new Animator(resources.resources(), resources.set());
        animator.play("attack");
        Fighter attacker = new Fighter("attacker", null);
        attacker.setBox(x, 0, 8, 8);
        attacker.add(new AnimationComponent(animator)).setFlipX(flipX);
        attacker.add(new Hitbox().setFrameBox("hit"));
        world.add(attacker);
        return attacker;
    }

    private Fighter targetAt(float x) {
        Fighter fighter = new Fighter("target", null);
        fighter.setBox(x, 0, 8, 8);
        fighter.add(new Hurtbox());
        world.add(fighter);
        return fighter;
    }

    @Test
    void theBoxOfTheFramesOfARealAnimation(@TempDir Path folder) throws Exception {
        AnimationResources resources = AnimationResources.create(folder, "\"attack\": {\"frames\": [{\"rect\": "
                + "[0, 0, 8, 8], \"duration\": 1, \"boxes\": {\"hit\": [8, 0, 8, 8]}}]}").load();
        animatedAttacker(resources, 0, false);
        Fighter right = targetAt(10);
        animatedAttacker(resources, 100, true);
        Fighter left = targetAt(86);
        Fighter behind = targetAt(110);

        world.update(TICK);
        assertEquals(1, right.received, "the box at the right of the attacker");
        assertEquals(1, left.received, "the mirrored box at the left of the other");
        assertEquals(0, behind.received);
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
