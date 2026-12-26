package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.inputs.TestInputs;
import io.github.mightycode.mightylib.inputs.EInputState;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.IInputSource;
import io.github.mightycode.mightylib.inputs.InputManager;
import io.github.mightycode.mightylib.inputs.InputRegistry;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import org.joml.Vector4f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// State and activation of an element updated by itself, without window nor GL (fake action, fake element)
class GUITest {
    // The registry is shared by the whole JVM : identifiers unique to this class
    private static final InputAction VALIDATE = InputAction.of("test_gui:validate");
    private static final InputAction NOT_BOUND = InputAction.of("test_gui:not_bound");
    private static final InputRegistry REGISTRY = TestInputs.Registry(VALIDATE, NOT_BOUND);

    // An action whose state is set by the test
    private static class FakeAction implements IAction {
        boolean pressed, released, held;

        @Override
        public boolean getState(IInputSource inputs) {
            return held;
        }

        @Override
        public boolean actionPressed(IInputSource inputs) {
            return pressed;
        }

        @Override
        public boolean actionReleased(IInputSource inputs) {
            return released;
        }

        void nextTick() {
            pressed = false;
            released = false;
        }
    }

    private static class FakeGUI extends GUI {
        boolean hovered;

        FakeGUI() {
            super(null);
        }

        @Override
        public boolean GUIMouseSelected() {
            return hovered;
        }

        @Override
        public void bounds(Vector4f destination) {
            destination.zero();
        }

        @Override
        public void display() {
        }

        @Override
        public void unload() {
        }
    }

    private FakeAction validate;
    private InputManager inputManager;
    private FakeGUI first;

    @BeforeEach
    void setUp() {
        validate = new FakeAction();
        inputManager = TestInputs.Manager(REGISTRY);
        inputManager.init(new ActionInput[]{new ActionInput(VALIDATE, validate)});

        first = new FakeGUI();
    }

    @Test
    void theDefaultTriggerIsPressed() {
        assertEquals(EInputState.Pressed, first.getTrigger());
    }

    @Test
    void onlyPressedAndReleasedCanTriggerAnElement() {
        first.setTrigger(EInputState.Released);
        assertEquals(EInputState.Released, first.getTrigger());

        assertThrows(IllegalArgumentException.class, () -> first.setTrigger(EInputState.Press));
        assertThrows(IllegalArgumentException.class, () -> first.setTrigger(EInputState.Release));
    }

    // Updates the element with the actions, then tells if it is activated
    private boolean activated(GUI gui, InputAction... actions) {
        gui.update(inputManager, actions);
        return gui.isActivated();
    }

    @Test
    void anElementIsNotActivatedUnlessSelected() {
        validate.pressed = true;

        assertFalse(activated(first, VALIDATE));

        first.forceSelect(true);
        assertTrue(activated(first, VALIDATE));
    }

    @Test
    void anElementUnderTheMouseIsSelected() {
        validate.pressed = true;
        first.hovered = true;

        assertTrue(activated(first, VALIDATE));
    }

    @Test
    void aForcedUnselectedElementIsNotActivatedEvenUnderTheMouse() {
        validate.pressed = true;
        first.hovered = true;
        first.forceUnselect(true);

        assertFalse(activated(first, VALIDATE));
    }

    @Test
    void theTriggerChoosesBetweenPressAndRelease() {
        first.forceSelect(true);

        validate.pressed = true;
        assertTrue(activated(first, VALIDATE));

        first.setTrigger(EInputState.Released);
        assertFalse(activated(first, VALIDATE));

        validate.pressed = false;
        validate.released = true;
        assertTrue(activated(first, VALIDATE));
    }

    @Test
    void anUnknownOrMissingActionNeverActivates() {
        first.forceSelect(true);

        assertFalse(activated(first, NOT_BOUND));
        assertFalse(activated(first));
    }

    @Test
    void theActivationLastsUntilTheNextUpdate() {
        first.forceSelect(true);
        validate.pressed = true;
        assertTrue(activated(first, VALIDATE));
        assertTrue(first.isActivated());

        validate.nextTick();
        assertFalse(activated(first, VALIDATE));
    }

    // States

    @Test
    void anElementIsNormalBeforeItsFirstUpdate() {
        assertEquals(EGUIState.NORMAL, first.state());
        assertFalse(first.isActivated());
    }

    @Test
    void theStateGoesFromNormalToHoveredToPressedAndBack() {
        first.update(inputManager, VALIDATE);
        assertEquals(EGUIState.NORMAL, first.state());

        first.forceSelect(true);
        first.update(inputManager, VALIDATE);
        assertEquals(EGUIState.HOVERED, first.state());

        // Held: pressed, activated at the tick it goes down only
        validate.pressed = true;
        validate.held = true;
        first.update(inputManager, VALIDATE);
        assertEquals(EGUIState.PRESSED, first.state());
        assertTrue(first.isActivated());

        validate.nextTick();
        first.update(inputManager, VALIDATE);
        assertEquals(EGUIState.PRESSED, first.state());
        assertFalse(first.isActivated());

        validate.held = false;
        validate.released = true;
        first.update(inputManager, VALIDATE);
        assertEquals(EGUIState.HOVERED, first.state());

        first.forceSelect(false);
        first.update(inputManager, VALIDATE);
        assertEquals(EGUIState.NORMAL, first.state());
    }

    @Test
    void aHeldActionPressesOnlyASelectedElement() {
        validate.held = true;
        first.update(inputManager, VALIDATE);
        assertEquals(EGUIState.NORMAL, first.state());

        first.hovered = true;
        first.update(inputManager, VALIDATE);
        assertEquals(EGUIState.PRESSED, first.state());
    }

    @Test
    void aReleasedTriggerActivatesAtTheReleaseAfterThePress() {
        first.setTrigger(EInputState.Released);
        first.forceSelect(true);

        validate.pressed = true;
        validate.held = true;
        assertFalse(activated(first, VALIDATE));
        assertEquals(EGUIState.PRESSED, first.state());

        validate.nextTick();
        validate.held = false;
        validate.released = true;
        assertTrue(activated(first, VALIDATE));
        assertEquals(EGUIState.HOVERED, first.state());
    }

    @Test
    void aDisabledElementIsNeitherHoveredNorActivated() {
        first.setEnabled(false);
        assertEquals(EGUIState.DISABLED, first.state());
        assertFalse(first.isEnabled());

        first.hovered = true;
        first.forceSelect(true);
        validate.pressed = true;
        validate.held = true;
        assertFalse(activated(first, VALIDATE));
        assertEquals(EGUIState.DISABLED, first.state());
    }

    @Test
    void anEnabledAgainElementIsNormalUntilItsUpdate() {
        first.forceSelect(true);
        first.update(inputManager, VALIDATE);
        first.setEnabled(false);
        first.setEnabled(true);
        assertEquals(EGUIState.NORMAL, first.state());

        first.update(inputManager, VALIDATE);
        assertEquals(EGUIState.HOVERED, first.state());
    }

    @Test
    void disablingAnActivatedElementCancelsItsActivation() {
        first.forceSelect(true);
        validate.pressed = true;
        assertTrue(activated(first, VALIDATE));

        first.setEnabled(false);
        assertFalse(first.isActivated());
    }
}
