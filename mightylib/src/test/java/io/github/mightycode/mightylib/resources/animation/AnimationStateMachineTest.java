package io.github.mightycode.mightylib.resources.animation;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.resources.animation.AnimationResources.*;
import static org.junit.jupiter.api.Assertions.*;

// The machine of states of an animator, without GL: transitions in order, one per update, any by priority, end of the
// clip, force, hooks, speed and duration of a state, no allocation per update
@ExtendWith(BareEngineExtension.class)
class AnimationStateMachineTest {
    @TempDir
    Path folder;

    private Animator animator;
    private AnimationStateMachine machine;
    private boolean moving;
    private boolean jumping;
    private boolean hurt;
    private final List<String> hooks = new ArrayList<>();

    @BeforeEach
    void setUp() throws IOException, InterruptedException {
        AnimationResources resources = AnimationResources.create(folder).load();
        animator = new Animator(resources.resources(), resources.set());
        machine = new AnimationStateMachine(animator);
    }

    // idle (walkLoop) <-> run by moving, jump (walk, once) back to idle at its end
    private void walkRunJump() {
        machine.state("idle", WALK_LOOP).to("run", () -> moving).to("jump", () -> jumping)
                .onEnter(() -> hooks.add("enter idle")).onExit(() -> hooks.add("exit idle"));
        machine.state("run", RUN).to("idle", () -> !moving).onEnter(() -> hooks.add("enter run"))
                .onExit(() -> hooks.add("exit run"));
        machine.state("jump", WALK).toWhenFinished("idle");
    }

    @Test
    void startEntersTheStateAndPlaysItsClip() {
        walkRunJump();
        assertNull(machine.current());
        assertFalse(machine.update(), "nothing before start");

        machine.start("idle");
        assertEquals("idle", machine.current());
        assertEquals(WALK_LOOP, animator.getCurrentName());
        assertEquals(List.of("enter idle"), hooks);
    }

    @Test
    void aTransitionWhoseConditionHoldsChangesTheState() {
        walkRunJump();
        machine.start("idle");
        assertFalse(machine.update());

        moving = true;
        assertTrue(machine.update());
        assertEquals("run", machine.current());
        assertEquals(RUN, animator.getCurrentName());
        assertEquals(List.of("enter idle", "exit idle", "enter run"), hooks, "left, then entered");

        moving = false;
        machine.update();
        assertEquals("idle", machine.current());
    }

    @Test
    void theTransitionsAreTriedInTheirOrder() {
        walkRunJump();
        machine.start("idle");
        moving = true;
        jumping = true;

        machine.update();
        assertEquals("run", machine.current(), "the first one added");
    }

    @Test
    void oneChangePerUpdate() {
        walkRunJump();
        machine.state("run").to("jump", () -> true);
        machine.start("idle");
        moving = true;

        machine.update();
        assertEquals("run", machine.current(), "not on to jump in the same update");
        machine.update();
        assertEquals("jump", machine.current());
    }

    @Test
    void theEndOfTheClip() {
        walkRunJump();
        machine.start("idle");
        jumping = true;
        machine.update();
        jumping = false;
        assertEquals("jump", machine.current());
        assertEquals(0, animator.getCurrentAnimation().getCurrentFrame(), "from its start");

        animator.update(WALK_TIME - 0.25f);
        machine.update();
        assertEquals("jump", machine.current());
        animator.update(0.25f);
        machine.update();
        assertEquals("idle", machine.current());
    }

    @Test
    void anyIsTriedFirstByPriority() {
        walkRunJump();
        machine.any("jump", () -> hurt, 1);
        machine.any("run", () -> hurt, 5);
        machine.start("idle");

        hurt = true;
        moving = false;
        machine.update();
        assertEquals("run", machine.current(), "the highest priority");

        // Never to the current state: the state's own transitions are tried
        machine.state("run").to("idle", () -> true);
        machine.update();
        assertEquals("jump", machine.current(), "the next any whose target is not the current state");
    }

    @Test
    void anyBeforeTheTransitionsOfTheState() {
        walkRunJump();
        machine.any("jump", () -> hurt, 0);
        machine.start("idle");
        moving = true;
        hurt = true;

        machine.update();
        assertEquals("jump", machine.current());
    }

    @Test
    void forceEntersAtOnceEvenTheSameState() {
        walkRunJump();
        machine.start("idle");
        animator.update(0.5f);

        machine.force("idle");
        assertEquals("idle", machine.current());
        assertEquals(0, animator.getCurrentAnimation().getCurrentFrame(), "played again from its start");
        assertEquals(List.of("enter idle", "exit idle", "enter idle"), hooks);

        machine.force("jump");
        assertEquals(WALK, animator.getCurrentName());
    }

    @Test
    void unknownStatesAreRefused() {
        walkRunJump();
        assertThrows(IllegalArgumentException.class, () -> machine.start("swim"));
        machine.state("idle").to("fly", () -> true);
        assertThrows(IllegalArgumentException.class, () -> machine.start("idle"), "a transition to no state");
    }

    @Test
    void theSpeedAndTheDurationOfAState() {
        machine.state("idle", WALK_LOOP).speed(2f).to("jump", () -> jumping);
        machine.state("jump", WALK).playFor(2 * WALK_TIME).toWhenFinished("idle");
        machine.start("idle");
        assertEquals(2f, animator.getCurrentAnimation().getAnimationSpeed());

        jumping = true;
        machine.update();
        jumping = false;
        Animation jump = animator.getCurrentAnimation();
        assertEquals(0.5f, jump.getTimeScale());
        animator.update(2 * WALK_TIME - 0.25f);
        assertFalse(jump.isAnimationFinished());
        animator.update(0.25f);
        assertTrue(jump.isAnimationFinished());

        assertThrows(IllegalArgumentException.class, () -> machine.state("idle").speed(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> machine.state("idle").playFor(-1f));
    }

    // A negative speed plays the clip backwards from its end: its last frame entered, then the end at its start
    @Test
    void aStateOfNegativeSpeedPlaysFromTheEnd() {
        machine.state("rewind", WALK).speed(-1f).toWhenFinished("idle");
        machine.state("idle", WALK_LOOP);
        machine.start("rewind");
        Animation rewind = animator.getCurrentAnimation();
        assertFalse(rewind.isAnimationFinished());
        assertEquals(1f, rewind.progress(), 1e-6f);
        assertFalse(machine.update(), "not finished at its entry");

        animator.update(WALK_TIME - 0.25f);
        assertFalse(rewind.isAnimationFinished());
        animator.update(0.25f);
        assertTrue(rewind.isAnimationFinished());
        assertEquals(0f, rewind.progress());
        assertTrue(machine.update());
        assertEquals("idle", machine.current());
    }

    // Entered while its set loads: from the end of its clip once loaded, not from its start (finished at once)
    @Test
    void aStateOfNegativeSpeedEnteredWhileTheSetLoadsPlaysFromTheEnd() throws IOException, InterruptedException {
        AnimationResources loading = AnimationResources.create(folder.resolve("later"));
        Animator ofSet = new Animator(loading.resources(), loading.set());
        AnimationStateMachine ofMachine = new AnimationStateMachine(ofSet);
        ofMachine.state("rewind", WALK).speed(-1f).toWhenFinished("idle");
        ofMachine.state("idle", WALK_LOOP);
        ofMachine.start("rewind");

        loading.load();
        ofSet.update(0f);
        Animation rewind = ofSet.getCurrentAnimation();
        assertEquals(WALK, rewind.clipPlayed().name());
        assertFalse(rewind.isAnimationFinished());
        assertEquals(1f, rewind.progress(), 1e-6f);
        assertFalse(ofMachine.update(), "not finished at its entry");
    }

    // Two states of the same clip: the one without a speed plays at 1, not at the speed the other left
    @Test
    void aStateWithoutSpeedPlaysAtOne() {
        machine.state("run", WALK_LOOP).speed(3f).to("walk", () -> jumping);
        machine.state("walk", WALK_LOOP);
        machine.start("run");
        assertEquals(3f, animator.getCurrentAnimation().getAnimationSpeed());

        jumping = true;
        machine.update();
        assertEquals("walk", machine.current());
        assertEquals(1f, animator.getCurrentAnimation().getAnimationSpeed());
    }

    @Test
    void theStatesKeepTheirOrderAndTheirClip() {
        walkRunJump();
        assertEquals(List.of("idle", "run", "jump"), machine.stateNames());
        assertSame(machine.getState("run"), machine.state("run", WALK), "the existing state");
        assertEquals(RUN, machine.getState("run").clip());
        assertEquals(1, machine.getState("run").transitionCount());
        assertNull(machine.getState("swim"));
    }

    @Test
    void anUpdateAllocatesNothing() {
        walkRunJump();
        machine.any("jump", () -> hurt, 3);
        machine.start("idle");
        java.util.function.IntConsumer ticks = count -> {
            for (int i = 0; i < count; ++i) {
                moving = i % 3 == 0;
                machine.update();
                animator.update(0.1f);
                animator.lateUpdate();
            }
        };
        // The animations of the clips made at their first play, the code compiled
        ticks.accept(50_000);
        Allocations.assertNoAllocationPerOperation(ticks, 2000);
    }
}
