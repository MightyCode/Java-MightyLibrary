package io.github.mightycode.mightylib.resources.animation;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static io.github.mightycode.mightylib.resources.animation.AnimationResources.*;
import static org.junit.jupiter.api.Assertions.*;

// The animations of an Animator without engine: current animation, names, changes, speeds
@ExtendWith(BareEngineExtension.class)
class AnimatorTest {
    @TempDir
    Path folder;

    private AnimationResources resources;
    private Animator animator;

    @BeforeEach
    void setUp() throws IOException, InterruptedException {
        resources = AnimationResources.create(folder).load();
        animator = new Animator(resources.resources());
    }

    private void addBoth() {
        animator.add(WALK, resources.set(), WALK);
        animator.add(RUN, resources.set(), RUN);
    }

    @Test
    void anEmptyAnimatorHasNoAnimation() {
        animator.update(1);
        animator.lateUpdate();

        assertNull(animator.getCurrentAnimation());
        assertNull(animator.getCurrentName());
        assertFalse(animator.isCurrentAnimationFinished());
        assertFalse(animator.isFrameChanged());
        assertEquals(0f, animator.getCurrentAnimationSpeed());
        animator.setCurrentAnimationSpeed(2);
        assertEquals(0f, animator.getCurrentAnimationSpeed());
    }

    @Test
    void theFirstAnimationIsTheCurrentOne() {
        addBoth();
        assertEquals(WALK, animator.getCurrentName());
        assertEquals(WALK, animator.getCurrentAnimation().clipPlayed().name());
        assertTrue(animator.animationChanged());
    }

    @Test
    void aNameAddedTwiceKeepsTheFirstAnimation() {
        animator.add(WALK, resources.set(), WALK);
        Animation first = animator.getCurrentAnimation();

        animator.add(WALK, resources.set(), RUN);
        animator.play(WALK);
        assertSame(first, animator.getCurrentAnimation());
        assertEquals(WALK, animator.getCurrentAnimation().clipPlayed().name());
    }

    @Test
    void onlyTheCurrentAnimationMoves() {
        addBoth();
        Animation walk = animator.getCurrentAnimation();
        animator.update(FIRST);
        assertEquals(1, walk.getCurrentFrame());

        animator.play(RUN);
        Animation run = animator.getCurrentAnimation();
        animator.update(SECOND);
        assertEquals(1, run.getCurrentFrame());
        assertEquals(1, walk.getCurrentFrame());
    }

    @Test
    void anotherAnimationStartsFromItsStart() {
        addBoth();
        animator.play(RUN);
        animator.update(SECOND);
        assertEquals(1, animator.getCurrentAnimation().getCurrentFrame());

        animator.play(WALK);
        animator.play(RUN);
        assertEquals(RUN, animator.getCurrentName());
        assertEquals(0, animator.getCurrentAnimation().getCurrentFrame());
    }

    @Test
    void theCurrentAnimationGoesOnUnlessRestarted() {
        addBoth();
        Animation walk = animator.getCurrentAnimation();
        animator.update(FIRST);
        animator.lateUpdate();

        animator.play(WALK);
        assertSame(walk, animator.getCurrentAnimation());
        assertEquals(1, walk.getCurrentFrame());
        assertFalse(animator.animationChanged());

        animator.play(WALK, true);
        assertEquals(0, walk.getCurrentFrame());
    }

    @Test
    void playForRestartsTheAnimationForThatTime() {
        addBoth();
        animator.play(RUN);
        animator.update(SECOND);

        // Run: one turn of 1 s played in 4 s
        animator.playFor(RUN, 4f);
        assertEquals(0, animator.getCurrentAnimation().getCurrentFrame());
        animator.update(1.5f);
        assertEquals(0, animator.getCurrentAnimation().getCurrentFrame());
        animator.update(0.5f);
        assertEquals(1, animator.getCurrentAnimation().getCurrentFrame());
    }

    @Test
    void theListenerOfTheAnimatorHearsEveryAnimation() {
        addBoth();
        int[] ends = new int[1];
        animator.setListener(new IAnimationListener() {
            @Override
            public void onAnimationEvent(Animation animation, String event, int frame) {
                // No event in these clips
            }

            @Override
            public void onAnimationEnd(Animation animation) {
                ++ends[0];
            }
        });
        animator.update(WALK_TIME);
        assertEquals(1, ends[0]);
        assertSame(animator.getListener(), animator.getCurrentAnimation().getListener());

        animator.play(RUN);
        assertSame(animator.getListener(), animator.getCurrentAnimation().getListener());
    }

    @Test
    void anUnknownNameChangesNothing() {
        addBoth();
        animator.lateUpdate();
        Animation walk = animator.getCurrentAnimation();

        animator.play("jump", true);
        assertSame(walk, animator.getCurrentAnimation());
        assertEquals(WALK, animator.getCurrentName());
        assertFalse(animator.animationChanged());
    }

    @Test
    void aChangeOfAnimationIsSeenUntilTheLateUpdate() {
        addBoth();
        animator.lateUpdate();
        assertFalse(animator.animationChanged());

        animator.play(RUN);
        assertTrue(animator.animationChanged());
        animator.lateUpdate();
        assertFalse(animator.animationChanged());
    }

    @Test
    void theEndOfTheCurrentAnimationIsSeen() {
        addBoth();
        animator.update(WALK_TIME);
        assertTrue(animator.isCurrentAnimationFinished());

        // A loop never ends
        animator.play(RUN);
        animator.update(10);
        assertFalse(animator.isCurrentAnimationFinished());
    }

    @Test
    void speedsOfTheCurrentOrOfAllAnimations() {
        addBoth();
        animator.setCurrentAnimationSpeed(2);
        assertEquals(2f, animator.getCurrentAnimationSpeed());
        animator.update(FIRST / 2);
        assertEquals(1, animator.getCurrentAnimation().getCurrentFrame());

        animator.setAllAnimationSpeed(3);
        assertEquals(3f, animator.getCurrentAnimationSpeed());
        animator.play(RUN);
        assertEquals(3f, animator.getCurrentAnimationSpeed());
    }

    @Test
    void aFrameChangeIsSeenOnlyUntilTheLateUpdate() {
        addBoth();
        // The first frame, seen once
        assertTrue(animator.isFrameChanged());
        animator.lateUpdate();
        assertFalse(animator.isFrameChanged());

        animator.update(FIRST / 2);
        assertFalse(animator.isFrameChanged());
        animator.update(FIRST / 2);
        assertTrue(animator.isFrameChanged());
        animator.lateUpdate();
        assertFalse(animator.isFrameChanged());

        // Back to the first frame of a loop: a change
        animator.play(RUN);
        animator.update(SECOND);
        animator.lateUpdate();
        animator.update(SECOND);
        assertEquals(0, animator.getCurrentAnimation().getCurrentFrame());
        assertTrue(animator.isFrameChanged());
    }

    @Test
    void clearRemovesTheAnimations() {
        addBoth();
        animator.clear();

        assertNull(animator.getCurrentAnimation());
        assertNull(animator.getCurrentName());
        animator.play(WALK);
        assertNull(animator.getCurrentAnimation());
    }

    // Built from a set: its first clip at first, the others found by their name
    @Test
    void anAnimatorOfASetPlaysItsClipsByName() {
        Animator ofSet = new Animator(resources.resources(), resources.set());
        assertEquals(WALK, ofSet.getCurrentName());

        ofSet.play(RUN);
        assertEquals(RUN, ofSet.getCurrentName());
        assertEquals(RUN, ofSet.getCurrentAnimation().clipPlayed().name());
        assertTrue(ofSet.animationChanged());

        // A name the loaded set has not: nothing changes
        ofSet.play("jump");
        assertEquals(RUN, ofSet.getCurrentName());
    }

    // The first clip played at first is the animation of its name: asking for it neither restarts nor changes it
    @Test
    void playingTheFirstClipOfTheSetByNameKeepsItsAnimation() {
        Animator ofSet = new Animator(resources.resources(), resources.set());
        Animation first = ofSet.getCurrentAnimation();
        ofSet.update(FIRST);
        ofSet.lateUpdate();

        ofSet.play(WALK);
        assertSame(first, ofSet.getCurrentAnimation());
        assertEquals(WALK, ofSet.getCurrentName());
        assertEquals(1, first.getCurrentFrame());
        assertFalse(ofSet.animationChanged());

        // Still the same after another clip
        ofSet.play(RUN);
        ofSet.play(WALK);
        assertSame(first, ofSet.getCurrentAnimation());
    }
}
