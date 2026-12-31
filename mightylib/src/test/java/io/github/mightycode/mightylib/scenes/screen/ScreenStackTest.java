package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputManager;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.inputs.Simulation;
import io.github.mightycode.mightylib.inputs.TestInputs;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadButton;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.screen.internal.ScreensAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// The stack of the screens of a scene, without window: the order of the hooks, the inputs, the pause and the batches
class ScreenStackTest {
    private static final InputAction JUMP = InputAction.of("test_screen_stack:jump");

    private final List<String> events = new ArrayList<>();
    private InputManager inputs;
    private FakeScreenHost host;
    private ScreenStack stack;

    // Writes its hooks but its updates; does what the test gives it in one of them
    private class Recorded extends Screen {
        final String name;
        String[] needed = {};
        String hook;
        Runnable inHook;
        int updates;
        boolean jumps;

        Recorded(String name) {
            this.name = name;
        }

        Recorded on(String hook, Runnable does) {
            this.hook = hook;
            inHook = does;
            return this;
        }

        private void record(String called) {
            assertSame(this, Views.current(), "its code runs as the current view");
            events.add(name + "." + called);
            if (called.equals(hook))
                inHook.run();
        }

        @Override
        protected String[] getInvolvedBatch() { return needed; }

        @Override
        protected void launch() { record("launch"); }

        @Override
        protected void update() {
            ++updates;
            jumps = inputs.getState(JUMP);
            if ("update".equals(hook))
                inHook.run();
        }

        @Override
        protected void unload() { record("unload"); }

        @Override
        protected void onCovered() { record("covered"); }

        @Override
        protected void onUncovered() { record("uncovered"); }

        @Override
        public String toString() { return name; }
    }

    @BeforeEach
    void setUp() {
        inputs = TestInputs.Manager(TestInputs.Registry(JUMP, MenuActions.BACK, MenuActions.PAUSE));
        inputs.init(new ActionInput[]{
                new ActionInput(JUMP, new InputGamepadButton(Gamepad.BUTTON_SOUTH)),
                new ActionInput(MenuActions.BACK, new InputGamepadButton(Gamepad.BUTTON_EAST)),
                new ActionInput(MenuActions.PAUSE, new InputGamepadButton(Gamepad.BUTTON_START))
        });
        host = new FakeScreenHost(inputs);
        stack = new ScreenStack(host);
    }

    private Recorded opened(String name) {
        Recorded screen = stack.open(new Recorded(name));
        stack.update();
        return screen;
    }

    private void assertEvents(String... expected) {
        assertEquals(List.of(expected), events);
        events.clear();
    }

    private void leaveScene() {
        try {
            ScreensAccess.stack().close(stack);
        } finally {
            ScreensAccess.stack().unloadBatches(stack);
        }
    }

    @Test
    void theChangesAreAppliedInTheirOrderAfterTheUpdate() {
        Recorded a = stack.open(new Recorded("a"));
        Recorded b = stack.open(new Recorded("b"));
        assertTrue(stack.isEmpty(), "asked only");
        assertFalse(a.isOpen());
        assertEvents();

        stack.update();
        assertEvents("a.launch", "a.covered", "b.launch");
        assertEquals(List.of(a, b), stack.screens());
        assertSame(b, stack.top());
        assertEquals(0, b.updates, "opened after the update of the tick");

        stack.update();
        assertEquals(1, b.updates);
        assertEquals(0, a.updates, "covered");

        stack.close(b);
        assertTrue(b.isOpen(), "asked only");
        stack.update();
        assertEquals(2, b.updates, "updated until it closes");
        assertEvents("b.unload", "a.uncovered");
        assertSame(a, stack.top());
        stack.update();
        assertEquals(1, a.updates);

        a.close();
        stack.update();
        assertEvents("a.unload");
        assertTrue(stack.isEmpty());
        assertNull(stack.top());
        assertFalse(a.isOpen());
    }

    @Test
    void aScreenOfTheMiddleClosesWithoutTheOthers() {
        Recorded a = opened("a"), b = opened("b"), c = opened("c");
        events.clear();
        stack.close(b);
        stack.update();
        assertEvents("b.unload");
        assertEquals(List.of(a, c), stack.screens());

        stack.close(c);
        stack.update();
        assertEvents("c.unload", "a.uncovered");
    }

    @Test
    void closingAllGoesFromTheTopAndUncoversNone() {
        opened("a");
        opened("b");
        events.clear();
        // Asked before: opened, then closed in the same tick
        stack.open(new Recorded("c"));
        stack.closeAll();
        stack.update();
        assertEvents("b.covered", "c.launch", "c.unload", "b.unload", "a.unload");
        assertTrue(stack.isEmpty());

        stack.closeAll();
        stack.update();
        assertEvents();
    }

    @Test
    void whatAHookAsksIsAppliedInTheSameTickAfterTheOthers() {
        Recorded confirmation = new Recorded("confirmation");
        stack.open(new Recorded("a").on("launch", () -> stack.open(confirmation)));
        stack.open(new Recorded("b"));
        stack.update();
        assertEvents("a.launch", "a.covered", "b.launch", "b.covered", "confirmation.launch");
        assertSame(confirmation, stack.top());

        // From its update: after it
        confirmation.on("update", stack::closeAll);
        stack.update();
        assertTrue(stack.isEmpty());
    }

    @Test
    void hooksThatNeverEndAreStopped() {
        class Endless extends Screen {
            @Override
            protected void launch() {
                close();
                stack().open(new Endless());
            }
        }
        stack.open(new Endless());
        assertThrows(IllegalStateException.class, stack::update);
        leaveScene();
        assertTrue(stack.isEmpty());
    }

    @Test
    void aScreenOpensOnce() {
        Recorded a = new Recorded("a");
        assertThrows(IllegalStateException.class, a::close, "of no stack yet");
        assertThrows(IllegalArgumentException.class, () -> stack.close(a));
        stack.open(a);
        assertThrows(IllegalStateException.class, () -> stack.open(a), "asked already");
        stack.update();
        assertThrows(IllegalStateException.class, () -> stack.open(a), "open");
        assertThrows(IllegalStateException.class, () -> new ScreenStack(host).open(a), "in another stack");

        // Closed twice in a tick by two answers of the game: once
        stack.close(a);
        stack.close(a);
        stack.update();
        a.close();
        stack.update();
        assertEvents("a.launch", "a.unload");
        assertThrows(IllegalStateException.class, () -> stack.open(a), "closed");
    }

    @Test
    void theScreenOnTopAloneReadsTheInputs() {
        Recorded a = opened("a"), b = opened("b");
        inputs.simulatePress(JUMP, Simulation.UNTIL_RELEASE);
        inputs.updateInputs();
        stack.update();
        assertTrue(b.jumps);
        assertFalse(inputs.getState(JUMP), "the scene");

        stack.close(b);
        stack.update();
        stack.update();
        assertTrue(a.jumps);
        stack.close(a);
        stack.update();
        assertTrue(inputs.getState(JUMP), "given back, held");
        assertFalse(inputs.inputPressed(JUMP));
    }

    @Test
    void theDriversOfAScreenAreTheInputsItWasGivenElseThoseOfTheWindow() {
        Recorded everyone = new Recorded("everyone"), onePlayer = new Recorded("one player");
        assertThrows(IllegalStateException.class, everyone::drivers, "not open yet");
        stack.open(everyone);
        stack.update();
        assertSame(inputs, everyone.drivers());

        InputManager player = TestInputs.Manager(TestInputs.Registry(JUMP));
        onePlayer.setInputs(player);
        assertSame(player, onePlayer.drivers());
        stack.open(onePlayer);
        stack.update();
        assertSame(player, onePlayer.drivers());
    }

    @Test
    void aReaderIsGivenBackWhenAHookThrows() {
        Recorded a = opened("a");
        a.on("update", () -> { throw new IllegalArgumentException("hook"); });
        assertThrows(IllegalArgumentException.class, stack::update);
        inputs.simulatePress(JUMP, 1);
        inputs.updateInputs();
        assertFalse(inputs.getState(JUMP));
        assertNull(Views.currentOrNull());
    }

    @Test
    void thePauseIsHeldWhileAScreenAsksForIt() {
        Recorded shop = new Recorded("shop");
        shop.setPausesGame(false);
        stack.open(shop);
        stack.update();
        assertFalse(host.clock.isPaused());

        Recorded a = opened("a"), b = opened("b");
        assertEquals(List.of(host.pause), host.clock.pauses(), "one pause for all");
        stack.close(a);
        stack.update();
        assertTrue(host.clock.isPaused(), "b asks for it");
        b.setPausesGame(false);
        assertFalse(host.clock.isPaused(), "at once");
        shop.setPausesGame(true);
        assertTrue(host.clock.isPaused(), "covered, it asks for it too");
        stack.closeAll();
        stack.update();
        assertFalse(host.clock.isPaused());
    }

    @Test
    void thePauseOfSomeoneElseIsNeverLifted() {
        Identifier other = Identifier.parse("test_screen_stack:gamepad_lost");
        host.clock.pause(other);
        opened("a");
        stack.closeAll();
        stack.update();
        assertEquals(List.of(other), host.clock.pauses());
    }

    // The clock of the game is the one of the engine
    @Test
    void twoContextsPauseApart() {
        FakeScreenHost second = new FakeScreenHost(TestInputs.Manager(TestInputs.Registry(MenuActions.BACK)),
                host.clock, "second");
        ScreenStack others = new ScreenStack(second);
        opened("a");
        others.open(new Recorded("b"));
        others.update();
        stack.closeAll();
        stack.update();
        assertTrue(host.clock.isPausedBy(second.pause));
        others.closeAll();
        others.update();
        assertFalse(host.clock.isPaused());
    }

    @Test
    void theNameOfThePauseIsThatOfTheContext() {
        assertEquals("mightylib:screens/main", SceneHost.PauseName("Main", true).toString());
        assertEquals("mightylib:screens/map_2", SceneHost.PauseName("map_2", false).toString());
        // Another name for each other context, valid whatever its text
        assertNotEquals(SceneHost.PauseName("Main", true), SceneHost.PauseName("main", false));
        assertNotEquals(SceneHost.PauseName("Été 1", false), SceneHost.PauseName("été 1", false));
        assertNotEquals(SceneHost.PauseName("a b", false), SceneHost.PauseName("a_b", false));
    }

    @Test
    void theBatchesAreHeldFromTheOpeningToTheClosing() {
        host.loading.addAll(List.of("menu", "icons", "scene"));
        Recorded a = new Recorded("a");
        a.needed = new String[]{"menu", "icons"};
        stack.open(a);
        stack.update();
        assertEquals(List.of("menu", "icons"), host.batches);
        assertSame(a, stack.top(), "it has the inputs already");
        assertTrue(host.clock.isPaused());
        stack.update();
        assertFalse(a.isLaunched());
        assertEvents();

        host.loading.remove("menu");
        stack.update();
        assertFalse(a.isLaunched(), "all its batches");

        // Whatever the scene still loads, and asked for meanwhile
        host.loading.remove("icons");
        host.waiting.put("tree", 1);
        a.on("launch", () -> host.waiting.put("icon", 1));
        stack.update();
        assertEvents("a.launch");
        assertEquals(0, a.updates, "its GL elements wait");
        host.waiting.remove("icon");
        stack.update();
        assertEquals(1, a.updates);

        // Whatever it answers now
        a.needed = new String[0];
        a.close();
        stack.update();
        assertEquals(List.of(), host.batches);
    }

    @Test
    void withoutBatchItOpensAtOnceWhateverTheSceneLoads() {
        host.loading.add("scene");
        opened("a");
        assertEvents("a.launch");
    }

    // One of them may wait forever: a texture of the scene in a batch never loaded
    @Test
    void theElementsOfTheSceneAreNotWaitedFor() {
        host.waiting.put("scene", 1);
        Recorded a = opened("a");
        stack.update();
        assertEquals(1, a.updates);

        // The one it asks for too is, and nothing asked after its launch
        Recorded b = new Recorded("b").on("launch", () -> host.waiting.put("scene", 2));
        stack.open(b);
        stack.update();
        host.waiting.put("later", 1);
        stack.update();
        assertEquals(0, b.updates);
        host.waiting.remove("scene");
        stack.update();
        assertEquals(1, b.updates);
    }

    @Test
    void theScreenOnTopShowsTheCursor() {
        Recorded a = opened("a");
        assertTrue(host.cursorShown);

        // A question answered with the keys only
        Recorded b = new Recorded("b");
        b.setShowsCursor(false);
        stack.open(b);
        stack.update();
        assertFalse(host.cursorShown);
        b.setShowsCursor(true);
        assertTrue(host.cursorShown);
        a.setShowsCursor(false);
        assertTrue(host.cursorShown, "a is not on top");

        b.close();
        stack.update();
        assertFalse(host.cursorShown);
        a.setShowsCursor(true);
        assertTrue(host.cursorShown);
        leaveScene();
        assertFalse(host.cursorShown, "as the game wants it again");
    }

    @Test
    void goingBackClosesAScreenThatStillLoads() {
        host.loading.add("menu");
        Recorded a = new Recorded("a");
        a.needed = new String[]{"menu"};
        stack.open(a);
        stack.update();
        press(MenuActions.BACK);
        assertFalse(a.isOpen());
        assertFalse(host.clock.isPaused());
        assertEvents();

        Recorded pause = new Recorded("pause");
        pause.needed = new String[]{"menu"};
        stack.setPauseScreen(() -> pause);
        press(MenuActions.PAUSE);
        assertTrue(pause.isOpen());
        press(MenuActions.PAUSE);
        assertFalse(pause.isOpen());
    }

    private Screen withBackSound(Screen screen) {
        host.sounds.put("back", new SoundData("back", "sounds/back.wav"));
        return screen.setMoveSound("back").setBackSound("back");
    }

    private void assertPlayed(int times) {
        assertEquals(Collections.nCopies(times, "back"), host.played);
        host.played.clear();
    }

    @Test
    void goingBackIsHeard() {
        stack.open(withBackSound(new Recorded("a")));
        stack.update();
        assertPlayed(0);
        press(MenuActions.BACK);
        assertTrue(stack.isEmpty());
        assertPlayed(1);

        stack.setPauseScreen(() -> withBackSound(new Recorded("pause")));
        press(MenuActions.PAUSE);
        assertPlayed(0);
        press(MenuActions.PAUSE);
        assertTrue(stack.isEmpty());
        assertPlayed(1);

        // The same key for both, as Escape
        press(MenuActions.PAUSE);
        press(MenuActions.PAUSE, MenuActions.BACK);
        assertTrue(stack.isEmpty());
        assertPlayed(1);

        // The code closes it, or nothing gives it a sound
        stack.open(withBackSound(new Recorded("b"))).close();
        stack.update();
        stack.open(new Recorded("silent"));
        stack.update();
        press(MenuActions.BACK);
        assertTrue(stack.isEmpty());
        assertPlayed(0);
    }

    @Test
    void whatDoesNotGoBackIsNotHeard() {
        Screen kept = stack.open(withBackSound(new Recorded("a")).setClosesOnBack(false));
        stack.update();
        press(MenuActions.BACK);
        assertTrue(kept.isOpen());
        assertPlayed(0);
        kept.close();
        stack.update();

        // Its sounds may not be there while it loads
        host.loading.add("menu");
        Recorded loading = new Recorded("b");
        loading.needed = new String[]{"menu"};
        stack.open(withBackSound(loading));
        stack.update();
        press(MenuActions.BACK);
        assertTrue(stack.isEmpty());
        assertPlayed(0);
    }

    // Another screen says it again: its name may be another mistake
    @Test
    void aSoundThatIsNotFoundIsReportedOnceByScreen() {
        List<String> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING && entry.message().contains("no_such_back"))
                warnings.add(entry.message());
        };
        Logger.AddListener(listener);
        try {
            for (int i = 1; i <= 2; ++i) {
                Screen screen = stack.open(new Screen() {
                    @Override
                    protected void back() {}
                }.setBackSound("no_such_back"));
                stack.update();
                assertEquals(i - 1, warnings.size(), "looked for when it is used");
                press(MenuActions.BACK);
                press(MenuActions.BACK);
                assertEquals(i, warnings.size());
                screen.close();
                stack.update();
            }
        } finally {
            Logger.RemoveListener(listener);
        }
        assertEquals(List.of(), host.played);
    }

    // Unloaded in between, its GL elements would be sent again
    @Test
    void aBatchPassedFromAScreenToTheNextStaysLoaded() {
        Recorded a = new Recorded("a"), b = new Recorded("b");
        a.needed = new String[]{"menu"};
        b.needed = new String[]{"menu"};
        stack.open(a);
        stack.update();
        a.close();
        stack.open(b);
        stack.update();
        assertEquals(List.of("menu"), host.batches);
        assertEquals(List.of(), host.dropped);

        // Kept until the next scene has loaded its own
        ScreensAccess.stack().close(stack);
        assertEquals(List.of("menu"), host.batches);
        ScreensAccess.stack().unloadBatches(stack);
        assertEquals(List.of(), host.batches);
    }

    @Test
    void closedDuringItsLoadingItIsNeverLaunched() {
        host.loading.add("menu");
        Recorded a = new Recorded("a");
        a.needed = new String[]{"menu"};
        stack.open(a);
        stack.update();
        a.close();
        stack.update();
        assertEvents();
        assertEquals(List.of(), host.batches);
        assertFalse(host.clock.isPaused());
    }

    @Test
    void coveredDuringItsLoadingItIsToldAtItsLaunch() {
        host.loading.add("menu");
        Recorded a = new Recorded("a");
        a.needed = new String[]{"menu"};
        stack.open(a);
        stack.open(new Recorded("b"));
        stack.update();
        assertEvents("b.launch");
        host.loading.clear();
        stack.update();
        assertEvents("a.launch", "a.covered");
    }

    // The image drawn meanwhile stays while the next scene loads
    @Test
    void theScreensStayOpenOnceAnotherSceneIsAsked() {
        Recorded a = opened("a"), b = opened("b");
        events.clear();
        b.close();
        host.sceneChangePending = true;
        Recorded over = stack.open(new Recorded("over"));
        stack.update();
        assertEquals(List.of(a, b, over), stack.screens(), "what is opened is drawn too");
        assertTrue(host.clock.isPaused());
        assertEvents("b.covered", "over.launch");

        leaveScene();
        assertEvents("over.unload", "b.unload", "a.unload");
        assertFalse(host.clock.isPaused());
    }

    @Test
    void theClosingsKeptAreAppliedWhenTheSceneStaysAfterAll() {
        Recorded a = opened("a"), b = opened("b");
        events.clear();
        b.close();
        host.sceneChangePending = true;
        stack.update();
        assertSame(b, stack.top());
        host.sceneChangePending = false;
        stack.update();
        assertSame(a, stack.top());
        assertEvents("b.unload", "a.uncovered");

        stack.closeAll();
        host.sceneChangePending = true;
        stack.update();
        assertSame(a, stack.top());
        host.sceneChangePending = false;
        stack.update();
        assertTrue(stack.isEmpty());
        assertEvents("a.unload");
    }

    @Test
    void aSceneLeftClosesItsScreensAndOpensNoOther() {
        Recorded a = opened("a");
        opened("b").on("unload", () -> stack.open(new Recorded("d")));
        Recorded c = stack.open(new Recorded("c"));
        events.clear();
        leaveScene();
        assertEvents("b.unload", "a.unload");
        assertTrue(stack.isEmpty());
        assertFalse(host.clock.isPaused());
        assertThrows(IllegalStateException.class, () -> stack.open(c), "dropped");
        a.close();

        Recorded late = stack.open(new Recorded("late"));
        stack.closeAll();
        stack.update();
        assertEvents();
        assertFalse(late.isOpen());

        // The same scene set again
        ScreensAccess.stack().reopen(stack);
        opened("e");
        assertEvents("e.launch");
    }

    @Test
    void withoutScreenATickAndAFrameAllocateNothing() {
        ScreensAccess.IStackOfScene access = ScreensAccess.stack();
        opened("a");
        stack.closeAll();
        stack.update();
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                access.update(stack);
                assertFalse(access.isDrawn(stack));
                access.endFrame(stack);
            }
        }, 2000);
    }

    @Test
    void aHookThatThrowsKeepsNothingHeld() {
        Recorded a = new Recorded("a");
        a.needed = new String[]{"menu"};
        a.on("unload", () -> { throw new IllegalArgumentException("a"); });
        stack.open(a);
        opened("b").on("unload", () -> { throw new IllegalArgumentException("b"); });
        events.clear();

        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class, this::leaveScene);
        assertEquals("b", thrown.getMessage());
        assertEquals("a", thrown.getSuppressed()[0].getMessage());
        assertEvents("b.unload", "a.unload");
        assertEquals(List.of(), host.batches);
        assertFalse(host.clock.isPaused());
        assertTrue(stack.isEmpty());
        inputs.simulatePress(JUMP, 1);
        inputs.updateInputs();
        assertTrue(inputs.inputPressed(JUMP), "given back to the scene");
    }

    private void press(InputAction... actions) {
        for (InputAction action : actions)
            inputs.simulatePress(action, 1);
        inputs.updateInputs();
        stack.update();
        inputs.updateInputs();
        stack.update();
    }

    @Test
    void thePauseActionOpensThePauseScreenThenGoesBack() {
        press(MenuActions.PAUSE);
        assertTrue(stack.isEmpty(), "none given");

        stack.setPauseScreen(() -> new Recorded("pause"));
        press(MenuActions.PAUSE);
        Screen first = stack.top();
        assertEquals("pause", first.toString());
        assertTrue(host.clock.isPaused());
        press(MenuActions.PAUSE);
        assertTrue(stack.isEmpty());
        assertFalse(host.clock.isPaused());

        press(MenuActions.PAUSE);
        assertNotSame(first, stack.top());
        // The same key for both, as Escape
        press(MenuActions.PAUSE, MenuActions.BACK);
        assertTrue(stack.isEmpty());

        stack.removePauseScreen();
        press(MenuActions.PAUSE);
        assertTrue(stack.isEmpty());
    }

    @Test
    void thePauseGoesBackOnceForTheTwoActions() {
        int[] backs = {0};
        stack.setPauseScreen(() -> new Screen() {
            @Override
            protected void back() { ++backs[0]; }
        });
        press(MenuActions.PAUSE);
        press(MenuActions.PAUSE, MenuActions.BACK);
        assertEquals(1, backs[0]);
        press(MenuActions.PAUSE);
        assertEquals(2, backs[0]);
    }

    @Test
    void thePauseOpensOverNoScreenThatPausesNorOneAskedMeanwhile() {
        stack.setPauseScreen(() -> new Recorded("pause"));
        Recorded inventory = opened("inventory");
        press(MenuActions.PAUSE);
        assertEquals(List.of(inventory), stack.screens(), "it is not the pause: it does not close either");
        inventory.close();
        stack.update();

        Recorded asked = stack.open(new Recorded("asked"));
        press(MenuActions.PAUSE);
        assertEquals(List.of(asked), stack.screens());

        // A confirmation over the pause, then the pause again
        asked.close();
        stack.update();
        press(MenuActions.PAUSE);
        Recorded confirmation = opened("confirmation");
        press(MenuActions.PAUSE);
        assertSame(confirmation, stack.top());
        confirmation.close();
        stack.update();
        press(MenuActions.PAUSE);
        assertTrue(stack.isEmpty());
    }

    private Recorded openedPanel(String name) {
        Recorded panel = new Recorded(name);
        panel.setPausesGame(false);
        stack.open(panel);
        stack.update();
        return panel;
    }

    @Test
    void thePauseOpensOverAScreenThatLetsTheGameRun() {
        stack.setPauseScreen(() -> new Recorded("pause"));
        Recorded panel = openedPanel("panel");
        events.clear();
        press(MenuActions.PAUSE);
        assertEquals("[panel, pause]", stack.screens().toString());
        assertTrue(host.clock.isPaused());
        press(MenuActions.PAUSE);
        assertEquals(List.of(panel), stack.screens(), "given back");
        assertFalse(host.clock.isPaused());
        assertEvents("panel.covered", "pause.launch", "pause.unload", "panel.uncovered");

        // Asked in the same tick as the panel: over it
        panel.close();
        stack.update();
        Recorded asked = new Recorded("asked");
        asked.setPausesGame(false);
        stack.open(asked);
        press(MenuActions.PAUSE);
        assertEquals("[asked, pause]", stack.screens().toString());
    }

    // Escape is both actions
    @Test
    void theKeyThatGoesBackClosesTheScreenBeforeItPauses() {
        stack.setPauseScreen(() -> new Recorded("pause"));
        Recorded panel = openedPanel("panel");
        press(MenuActions.PAUSE, MenuActions.BACK);
        assertTrue(stack.isEmpty());
        press(MenuActions.PAUSE, MenuActions.BACK);
        assertEquals("[pause]", stack.screens().toString());
        press(MenuActions.PAUSE, MenuActions.BACK);

        panel = openedPanel("question");
        panel.setClosesOnBack(false);
        press(MenuActions.PAUSE, MenuActions.BACK);
        assertEquals(List.of(panel), stack.screens());
        press(MenuActions.PAUSE);
        assertEquals("[question, pause]", stack.screens().toString());
    }

    // The screen may close in the update that sees the press, or still be loading
    @Test
    void thePauseIsReadBeforeTheScreenThatLetsTheGameRunChanges() {
        stack.setPauseScreen(() -> new Recorded("pause"));
        Recorded panel = openedPanel("panel");
        panel.on("update", panel::close);
        press(MenuActions.PAUSE);
        assertEquals("[pause]", stack.screens().toString());
        stack.closeAll();
        stack.update();

        Recorded loading = new Recorded("loading");
        loading.needed = new String[]{"level"};
        host.loading.add("level");
        loading.setPausesGame(false);
        stack.open(loading);
        stack.update();
        press(MenuActions.PAUSE);
        assertEquals("[loading, pause]", stack.screens().toString());
    }

    @Test
    void thePauseNeverOpensOverAPauseAlreadyThere() {
        stack.setPauseScreen(() -> new Recorded("pause")).setPausesOnFocusLost(true);
        // Its scene is paused by the one below
        Recorded shop = opened("shop");
        Recorded panel = openedPanel("panel");
        press(MenuActions.PAUSE);
        assertNull(stack.openPause());
        host.focused = false;
        stack.update();
        assertEquals(List.of(shop, panel), stack.screens());
        stack.closeAll();
        host.focused = true;
        stack.update();

        // The pause of a game played online, which goes on
        stack.setPauseScreen(() -> {
            Recorded pause = new Recorded("online");
            pause.setPausesGame(false);
            return pause;
        });
        press(MenuActions.PAUSE);
        Recorded options = openedPanel("options");
        press(MenuActions.PAUSE);
        host.focused = false;
        stack.update();
        assertNull(stack.openPause());
        assertEquals("[online, options]", stack.screens().toString());
        options.close();
        stack.update();
        press(MenuActions.PAUSE);
        assertTrue(stack.isEmpty(), "it goes back from it, and opens no other");
    }

    // The button that closes a screen: hidden from the screen below and from the scene until it is released
    @Test
    void theButtonThatClosesIsReadReleased() {
        opened("below");
        opened("above");
        inputs.simulatePress(MenuActions.BACK, Simulation.UNTIL_RELEASE);
        inputs.simulatePress(JUMP, Simulation.UNTIL_RELEASE);
        inputs.updateInputs();
        stack.update();
        assertEquals("below", stack.top().toString());
        for (int i = 0; i < 3; ++i) {
            inputs.updateInputs();
            stack.update();
        }
        Recorded below = (Recorded) stack.top();
        assertNotNull(below, "held, it does not close the one below");
        assertTrue(below.jumps, "another action goes on");

        inputs.simulateRelease(MenuActions.BACK);
        inputs.updateInputs();
        stack.update();
        press(MenuActions.BACK);
        assertTrue(stack.isEmpty());
    }

    // An opening hides nothing: what is held is read held by the screen
    @Test
    void anOpeningKeepsWhatIsHeld() {
        inputs.simulatePress(MenuActions.PAUSE, Simulation.UNTIL_RELEASE);
        inputs.updateInputs();
        boolean[] held = {false};
        stack.open(new Recorded("options").on("update", () -> held[0] = inputs.getState(MenuActions.PAUSE)));
        stack.update();
        inputs.updateInputs();
        stack.update();
        assertTrue(held[0]);
    }

    @Test
    void theCodeOpensThePauseOfTheScene() {
        assertNull(stack.openPause(), "the scene has none");
        stack.setPauseScreen(() -> new Recorded("pause"));
        Screen pause = stack.openPause();
        assertEquals("pause", pause.toString());
        assertNull(stack.openPause(), "asked already");
        assertFalse(pause.isOpen(), "at the end of the tick");
        stack.update();
        assertSame(pause, stack.top());
        assertNull(stack.openPause(), "open already");
        press(MenuActions.PAUSE);
        assertTrue(stack.isEmpty());

        Recorded inventory = opened("inventory");
        assertNull(stack.openPause());
        inventory.close();
        openedPanel("panel");
        pause = stack.openPause();
        assertNull(stack.openPause(), "asked already");
        stack.update();
        assertSame(pause, stack.top());
        leaveScene();
        assertNull(stack.openPause(), "the scene is left");
    }

    @Test
    void theCodeOpensAPauseOfItsOwn() {
        Recorded unplugged = new Recorded("unplugged");
        assertSame(unplugged, stack.openPause(unplugged));
        stack.update();
        assertSame(unplugged, stack.top());
        assertTrue(host.clock.isPaused());
        press(MenuActions.PAUSE);
        assertTrue(stack.isEmpty(), "closed as the pause of the scene, which has none here");

        // Over another screen, which is not a pause
        Recorded inventory = opened("inventory");
        stack.openPause(new Recorded("unplugged"));
        stack.update();
        press(MenuActions.PAUSE);
        assertSame(inventory, stack.top());
        press(MenuActions.PAUSE);
        assertSame(inventory, stack.top());
        assertThrows(IllegalStateException.class, () -> stack.openPause(unplugged));
    }

    @Test
    void theFocusLostOpensThePauseOnlyWhenAsked() {
        stack.setPauseScreen(() -> new Recorded("pause"));
        host.focused = false;
        stack.update();
        assertTrue(stack.isEmpty());

        // Already without it: nothing was lost
        stack.setPausesOnFocusLost(true);
        stack.update();
        assertTrue(stack.isEmpty());
        host.focused = true;
        stack.update();
        host.focused = false;
        stack.update();
        assertEquals("pause", stack.top().toString());
        host.focused = true;
        stack.update();
        assertFalse(stack.isEmpty(), "coming back closes nothing");

        // Lost under a screen: nothing at its closing
        host.focused = false;
        stack.update();
        stack.closeAll();
        stack.update();
        stack.update();
        assertTrue(stack.isEmpty());
    }

    @Test
    void theFocusLostPausesOverAScreenThatLetsTheGameRun() {
        stack.setPauseScreen(() -> new Recorded("pause")).setPausesOnFocusLost(true);
        Recorded panel = openedPanel("panel");
        host.focused = false;
        stack.update();
        assertEquals("[panel, pause]", stack.screens().toString());
        host.focused = true;
        stack.update();
        press(MenuActions.PAUSE);
        assertEquals(List.of(panel), stack.screens());

        stack.setFocusLostScreen(() -> new Recorded("away"));
        host.focused = false;
        stack.update();
        assertEquals("[panel, away]", stack.screens().toString());
        press(MenuActions.PAUSE);
        stack.update();
        assertEquals(List.of(panel), stack.screens(), "once for each time they leave");
    }

    // The first tick of a scene set again: the focus was lost while it was left or loading
    @Test
    void aFocusLostWhileTheSceneLoadsOpensNothing() {
        stack.setPauseScreen(() -> new Recorded("pause")).setPausesOnFocusLost(true);
        stack.update();
        leaveScene();
        ScreensAccess.stack().reopen(stack);
        host.focused = false;
        stack.update();
        assertTrue(stack.isEmpty());
    }

    @Test
    void theFocusLostScreenOpensWithoutThePauseAction() {
        stack.setFocusLostScreen(() -> new Recorded("away"));
        stack.update();
        press(MenuActions.PAUSE);
        assertTrue(stack.isEmpty(), "the action is the one of the scene");

        host.focused = false;
        stack.update();
        assertEquals("away", stack.top().toString());
        assertTrue(host.clock.isPaused());
        press(MenuActions.PAUSE);
        assertTrue(stack.isEmpty(), "closed as a pause");
        stack.update();
        assertTrue(stack.isEmpty(), "once for each time they leave");

        host.focused = true;
        stack.update();
        host.focused = false;
        stack.update();
        assertEquals("away", stack.top().toString());
    }

    @Test
    void theFocusLostScreenOpensForAPlayerAlreadyAway() {
        host.focused = false;
        stack.update();
        stack.setFocusLostScreen(() -> new Recorded("away"));
        stack.update();
        assertEquals("away", stack.top().toString());

        // Removed then set again while they are away: the same absence
        stack.closeAll();
        stack.removeFocusLostScreen();
        stack.update();
        stack.setFocusLostScreen(() -> new Recorded("away"));
        stack.update();
        assertTrue(stack.isEmpty());

        // The scene set again starts afresh
        leaveScene();
        ScreensAccess.stack().reopen(stack);
        stack.update();
        assertEquals("away", stack.top().toString());
    }

    @Test
    void theFocusLostUnderAScreenOpensNothingAtItsClosing() {
        stack.setFocusLostScreen(() -> new Recorded("away"));
        Recorded inventory = opened("inventory");
        host.focused = false;
        stack.update();
        assertSame(inventory, stack.top());
        inventory.close();
        stack.update();
        stack.update();
        assertTrue(stack.isEmpty());

        // Nor over the pause the code asks for in the same tick
        host.focused = true;
        stack.update();
        host.focused = false;
        Recorded unplugged = stack.openPause(new Recorded("unplugged"));
        stack.update();
        assertEquals(List.of(unplugged), stack.screens());
    }

    @Test
    void theFocusLostScreenReplacesThePauseOfTheScene() {
        stack.setPauseScreen(() -> new Recorded("pause")).setPausesOnFocusLost(true)
                .setFocusLostScreen(() -> new Recorded("away"));
        stack.update();
        host.focused = false;
        stack.update();
        assertEquals("[away]", stack.screens().toString());
        stack.closeAll();
        host.focused = true;
        stack.update();
        press(MenuActions.PAUSE);
        assertEquals("[pause]", stack.screens().toString());
        stack.closeAll();
        stack.update();

        stack.removeFocusLostScreen();
        host.focused = false;
        stack.update();
        assertEquals("[pause]", stack.screens().toString());
    }

    // Steps of a tenth of a second (FakeScreenHost)
    private Recorded sliding(String name, float seconds) {
        Recorded screen = new Recorded(name);
        screen.setSlide(EDirection.Left, seconds);
        stack.open(screen);
        stack.update();
        return screen;
    }

    private static void assertShown(boolean shown, ScreenStack stack) {
        assertEquals(shown, ScreensAccess.stack().isDrawn(stack));
    }

    @Test
    void aScreenThatSlidesIsUnloadedOnceItIsOut() {
        Recorded below = opened("below");
        Recorded sliding = sliding("sliding", 0.2f);
        events.clear();
        assertSame(sliding, stack.top(), "at once");
        stack.update();
        stack.update();
        stack.update();

        sliding.close();
        stack.update();
        assertSame(below, stack.top(), "at once");
        assertFalse(sliding.isOpen());
        assertEvents("below.uncovered");
        int updates = sliding.updates;
        stack.update();
        assertEvents();
        sliding.close();
        stack.update();
        assertEvents("sliding.unload");
        assertEquals(updates, sliding.updates);
        stack.update();
        assertEvents();
        assertThrows(IllegalStateException.class, () -> stack.open(sliding));
    }

    @Test
    void thePauseEndsBeforeTheSlide() {
        Recorded sliding = sliding("sliding", 1f);
        for (int i = 0; i < 10; ++i)
            stack.update();
        assertTrue(host.clock.isPaused());
        sliding.close();
        stack.update();
        assertFalse(host.clock.isPaused());
        assertTrue(stack.isEmpty());
        assertShown(true, stack);
        leaveScene();
        assertShown(false, stack);
        assertEvents("sliding.launch", "sliding.unload");
    }

    // Three tenths of a second on the way in: as much on the way out
    @Test
    void closedWhileItComesItGoesBackFromThere() {
        Recorded sliding = sliding("sliding", 1f);
        for (int i = 0; i < 2; ++i)
            stack.update();
        sliding.close();
        stack.update();
        for (int i = 0; i < 2; ++i) {
            stack.update();
            assertShown(true, stack);
        }
        stack.update();
        stack.update();
        assertShown(false, stack);
    }

    @Test
    void closeAllLetsEachOneGoAway() {
        sliding("a", 0.1f);
        sliding("b", 0.3f);
        for (int i = 0; i < 4; ++i)
            stack.update();
        events.clear();
        stack.closeAll();
        stack.update();
        assertEvents();
        stack.update();
        assertEvents("a.unload");
        stack.update();
        stack.update();
        stack.update();
        assertEvents("b.unload");
    }

    // Launched, its GL elements not there yet: it was never drawn
    @Test
    void aScreenClosedWhileItLoadsHasNothingToShow() {
        Recorded sliding = new Recorded("sliding").on("launch", () -> host.waiting.put("icon", 1));
        sliding.setSlide(EDirection.Right, 1f);
        stack.open(sliding);
        stack.update();
        sliding.close();
        stack.update();
        assertEvents("sliding.launch", "sliding.unload");
    }

    @Test
    void aTransitionIsChecked() {
        Screen screen = new Recorded("a");
        assertThrows(IllegalArgumentException.class, () -> screen.setSlide(EDirection.None, 1));
        assertThrows(IllegalArgumentException.class, () -> screen.setSlide(EDirection.Up, -1));
        assertThrows(IllegalArgumentException.class, () -> screen.setVeil(null, Float.NaN));
        assertDoesNotThrow(() -> screen.setSlide(null, 0));
    }

    @Test
    void theStepsOfATransition() {
        ScreenTransition transition = new ScreenTransition();
        transition.open(1f, 0.5f);
        assertEquals(0, transition.veil(1));
        assertEquals(0, transition.slide(1));
        transition.move(0.25f, 1f, 0.5f);
        assertEquals(0.25f, transition.veil(1), 1e-6f);
        assertEquals(0.125f, transition.veil(0.5f), 1e-6f, "a frame between two ticks");
        assertEquals(0.875f, transition.slide(1), 1e-6f, "half the time: slowing down");
        assertFalse(transition.isOver());
        transition.move(0.75f, 1f, 0.5f);
        assertEquals(1, transition.veil(1));
        assertEquals(1, transition.slide(1));
        assertTrue(transition.isOver());

        // Without slide, only the veil is waited for
        transition.leave(1f, 0f);
        assertEquals(0, transition.slide(0));
        assertFalse(transition.isOver());
        transition.move(1f, 1f, 0f);
        assertTrue(transition.isOver());
    }

    @Test
    void aFactoryThatGivesNothingSaysSo() {
        stack.setPauseScreen(() -> null);
        assertThrows(NullPointerException.class, () -> press(MenuActions.PAUSE));
    }
}
