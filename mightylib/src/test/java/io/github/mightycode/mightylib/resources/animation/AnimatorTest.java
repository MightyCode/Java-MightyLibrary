package io.github.mightycode.mightylib.resources.animation;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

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

        // The clips of a set found later too
        Animator ofSet = new Animator(resources.resources(), resources.set());
        ofSet.setAllAnimationSpeed(0.5f);
        ofSet.play(RUN);
        assertEquals(0.5f, ofSet.getCurrentAnimationSpeed());
        assertThrows(IllegalArgumentException.class, () -> ofSet.setAllAnimationSpeed(Float.NaN));
        ofSet.setAllAnimationSpeed(-1);
        assertEquals(-1f, ofSet.getCurrentAnimationSpeed(), "backwards");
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

    // A clip of two frames that ends, an event on each
    private static final String BLINK = "blink";
    private static final String BLINK_CLIP = "\"" + BLINK + "\": {\"repeat\": 1, \"frames\": ["
            + "{\"rect\": [0, 0, 8, 8], \"duration\": 0.25, \"events\": [\"e0\"]},"
            + "{\"rect\": [8, 0, 8, 8], \"duration\": 0.25, \"events\": [\"e1\"]}]}";

    // The events and ends heard by the animator
    private static List<String> listen(Animator animator) {
        List<String> heard = new ArrayList<>();
        animator.setListener(new IAnimationListener() {
            @Override
            public void onAnimationEvent(Animation animation, String event, int frame) {
                heard.add(event);
            }

            @Override
            public void onAnimationEnd(Animation animation) {
                heard.add("end");
            }
        });
        return heard;
    }

    @Test
    void showPosesTheLastFrameWithoutEventsNorEnd() throws IOException, InterruptedException {
        AnimationResources blinking = AnimationResources.create(folder.resolve("blink"), BLINK_CLIP).load();
        Animator ofSet = new Animator(blinking.resources(), blinking.set());
        List<String> heard = listen(ofSet);

        ofSet.show(BLINK, -1);
        assertEquals(BLINK, ofSet.getCurrentName());
        assertTrue(ofSet.animationChanged());
        assertEquals(1, ofSet.getCurrentAnimation().getCurrentFrame());
        assertTrue(ofSet.isCurrentAnimationFinished(), "a clip that ends shown at its end");
        ofSet.update(1f);
        assertEquals(List.of(), heard);
    }

    @Test
    void showAFrameGoesOnFromItWithoutTheEventsOfThatFrame() throws IOException, InterruptedException {
        AnimationResources blinking = AnimationResources.create(folder.resolve("blink"), BLINK_CLIP).load();
        Animator ofSet = new Animator(blinking.resources(), blinking.set());
        List<String> heard = listen(ofSet);

        ofSet.show(BLINK, 0);
        assertFalse(ofSet.isCurrentAnimationFinished());
        ofSet.update(0.125f);
        assertEquals(List.of(), heard, "the frame shown is not entered");
        ofSet.update(0.125f);
        assertEquals(List.of("e1"), heard);
        ofSet.update(0.25f);
        assertEquals(List.of("e1", "end"), heard);
    }

    // A clip played twice, ended, then shown at its first frame: both turns again, at its own speed
    @Test
    void showStartsAFreshPlayOfTheClip() throws IOException, InterruptedException {
        String twice = "\"twice\": {\"repeat\": 2, \"frames\": ["
                + "{\"rect\": [0, 0, 8, 8], \"duration\": 0.25, \"events\": [\"e0\"]},"
                + "{\"rect\": [8, 0, 8, 8], \"duration\": 0.25, \"events\": [\"e1\"]}]}";
        AnimationResources twiceSet = AnimationResources.create(folder.resolve("twice"), twice).load();
        Animator ofSet = new Animator(twiceSet.resources(), twiceSet.set());
        ofSet.playFor("twice", 4f);
        ofSet.update(4f);
        assertTrue(ofSet.isCurrentAnimationFinished());
        List<String> heard = listen(ofSet);

        ofSet.show("twice", 0);
        assertFalse(ofSet.isCurrentAnimationFinished());
        ofSet.update(0.25f);
        ofSet.update(0.25f);
        ofSet.update(0.25f);
        assertEquals(List.of("e1", "e0", "e1"), heard, "the second turn too, at the speed of the clip");
        assertFalse(ofSet.isCurrentAnimationFinished());
        ofSet.update(0.25f);
        assertEquals(List.of("e1", "e0", "e1", "end"), heard);
    }

    @Test
    void showALoopingClipAtItsLastFrame() {
        Animator ofSet = new Animator(resources.resources(), resources.set());
        ofSet.show(WALK_LOOP, -1);
        assertEquals(2, ofSet.getCurrentAnimation().getCurrentFrame());
        assertFalse(ofSet.isCurrentAnimationFinished());
    }

    @Test
    void showAFrameTheClipHasNotIsRefused() {
        Animator ofSet = new Animator(resources.resources(), resources.set());
        assertThrows(IndexOutOfBoundsException.class, () -> ofSet.show(RUN, 2));
        assertThrows(IndexOutOfBoundsException.class, () -> ofSet.show(RUN, -2));
    }

    @Test
    void showWhileTheSetLoadsIsAppliedOnceLoaded() throws IOException, InterruptedException {
        AnimationResources loading = AnimationResources.create(folder.resolve("later"));
        Animator ofSet = new Animator(loading.resources(), loading.set());
        ofSet.show(RUN, 1);
        assertEquals(RUN, ofSet.getCurrentName());

        loading.load();
        List<String> heard = listen(ofSet);
        ofSet.update(0f);
        assertEquals(RUN, ofSet.getCurrentAnimation().clipPlayed().name());
        assertEquals(1, ofSet.getCurrentAnimation().getCurrentFrame());
        assertEquals(List.of(), heard);
    }

    // A restart drops the pose that waited for the set: the clip starts from its start once loaded
    @Test
    void aRestartDropsThePoseWaitingForTheSet() throws IOException, InterruptedException {
        AnimationResources loading = AnimationResources.create(folder.resolve("restarted"));
        Animator ofSet = new Animator(loading.resources(), loading.set());
        ofSet.show(RUN, 1);
        ofSet.getCurrentAnimation().restart();

        loading.load();
        ofSet.update(0f);
        assertEquals(RUN, ofSet.getCurrentAnimation().clipPlayed().name());
        assertEquals(0, ofSet.getCurrentAnimation().getCurrentFrame());
    }

    // The names play knows: the clips of the loaded set, any name while it loads
    @Test
    void hasTheClipsOfTheSet() throws IOException, InterruptedException {
        AnimationResources loading = AnimationResources.create(folder.resolve("names"));
        Animator ofSet = new Animator(loading.resources(), loading.set());
        assertTrue(ofSet.has("jump"), "not known while the set loads");
        assertFalse(ofSet.has(null));

        loading.load();
        assertTrue(ofSet.has(RUN));
        assertTrue(ofSet.has(WALK_LOOP));
        assertFalse(ofSet.has("jump"));
    }

    // The frames of the clip played under a name: 0 while unknown or loading
    @Test
    void frameCountOfTheClips() throws IOException, InterruptedException {
        AnimationResources loading = AnimationResources.create(folder.resolve("frames"));
        Animator ofSet = new Animator(loading.resources(), loading.set());
        assertEquals(0, ofSet.frameCount(RUN), "not known while the set loads");
        assertEquals(0, ofSet.frameCount(null));

        loading.load();
        assertEquals(2, ofSet.frameCount(RUN));
        assertEquals(3, ofSet.frameCount(WALK_LOOP));
        assertEquals(0, ofSet.frameCount("jump"));
        // Played once (an animation of the animator now): the same
        ofSet.play(RUN);
        assertEquals(2, ofSet.frameCount(RUN));

        // Added under a name of the animator, its clip unknown to the set: the fallback clip, 0
        addBoth();
        animator.add("idle", resources.set(), "jump");
        assertEquals(3, animator.frameCount(WALK));
        assertEquals(2, animator.frameCount(RUN));
        assertEquals(0, animator.frameCount("idle"));
        assertEquals(0, animator.frameCount(RUN + "?"));
        assertEquals(0, new Animator().frameCount(WALK));
    }

    // A set alone in a batch (or named by a script) brings its sheet, and lets it go with itself
    @Test
    void aSetBringsItsSheetWithoutABatchListingIt() throws IOException, InterruptedException {
        Path alone = folder.resolve("alone");
        // Known by the resources at their start
        Files.createDirectories(alone.resolve("batchs"));
        Files.write(alone.resolve("batchs/onlyset.batch"), ("{\"batchs\":[{\"type\":\"AnimationSetData\",\"files\":[\""
                + SET + "\"],\"regex\":[]}]}").getBytes(StandardCharsets.UTF_8));
        AnimationResources lone = AnimationResources.create(alone);
        Resources loaded = lone.resources();
        TextureData sheet = loaded.getResource(TextureData.class, "hero");
        assertFalse(sheet.isLoaded());

        loaded.loadBatch("onlyset");
        pump(loaded, () -> lone.set().isLoaded() && sheet.isLoaded());
        loaded.unloadBatch("onlyset");
        pump(loaded, () -> !lone.set().isLoaded() && !sheet.isLoaded());
    }

    private static void pump(Resources loaded, BooleanSupplier done) throws InterruptedException {
        long end = System.currentTimeMillis() + 10_000;
        while (!loaded.finishedCurrentLoading() || !done.getAsBoolean()) {
            assertTrue(System.currentTimeMillis() < end, "still loading");
            loaded.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        }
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
