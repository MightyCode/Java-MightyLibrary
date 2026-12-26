package io.github.mightycode.mightylib.inputs;

import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LAST;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT;

// The owner of the capture (the console) reads the mouse the game no longer sees, simulation included
class MouseRawTest {
    @Test
    void rawReadsIgnoreTheCapture() {
        FakeMouse mouse = new FakeMouse();
        mouse.setCaptured(true);
        mouse.left = true;
        mouse.updateInputs();

        assertFalse(mouse.getButton(GLFW_MOUSE_BUTTON_LEFT));
        assertFalse(mouse.buttonPressed(GLFW_MOUSE_BUTTON_LEFT));
        assertTrue(mouse.posX() < -1000);
        assertTrue(mouse.rawButtonPressed(GLFW_MOUSE_BUTTON_LEFT));
        assertTrue(mouse.getRawButton(GLFW_MOUSE_BUTTON_LEFT));
        assertEquals(new Vector2f(50, 60), mouse.getRawPos());
        // Without window the virtual coordinates are the pixels
        assertEquals(new Vector2f(50, 60), mouse.getRawVirtualPos());

        mouse.updateInputs();
        assertFalse(mouse.rawButtonPressed(GLFW_MOUSE_BUTTON_LEFT));
        assertTrue(mouse.getRawButton(GLFW_MOUSE_BUTTON_LEFT));

        // The capture ends with the button held: no press for the game
        mouse.setCaptured(false);
        mouse.updateInputs();
        assertTrue(mouse.getButton(GLFW_MOUSE_BUTTON_LEFT));
        assertFalse(mouse.buttonPressed(GLFW_MOUSE_BUTTON_LEFT));

        mouse.setCaptured(true);
        mouse.left = false;
        mouse.updateInputs();
        assertTrue(mouse.rawButtonReleased(GLFW_MOUSE_BUTTON_LEFT));
        assertFalse(mouse.buttonReleased(GLFW_MOUSE_BUTTON_LEFT));

        // A button that does not exist is never pressed nor released (no exception)
        for (int button : new int[]{-1, GLFW_MOUSE_BUTTON_LAST + 1}) {
            assertFalse(mouse.getRawButton(button));
            assertFalse(mouse.rawButtonPressed(button));
            assertFalse(mouse.rawButtonReleased(button));
        }
    }

    @Test
    void droppedEdgesLastUntilTheNextTick() {
        FakeMouse mouse = new FakeMouse();
        mouse.updateInputs();
        mouse.left = true;
        mouse.updateInputs();
        assertTrue(mouse.buttonPressed(GLFW_MOUSE_BUTTON_LEFT));
        mouse.simulateScroll(0, 2);

        // A change of focus during the tick: the press is for nobody, the button is still held
        mouse.dropEdges();
        assertFalse(mouse.buttonPressed(GLFW_MOUSE_BUTTON_LEFT));
        assertFalse(mouse.rawButtonPressed(GLFW_MOUSE_BUTTON_LEFT));
        assertTrue(mouse.getButton(GLFW_MOUSE_BUTTON_LEFT));
        assertEquals(0, mouse.getRawMouseScroll().y);

        mouse.left = false;
        mouse.updateInputs();
        assertTrue(mouse.buttonReleased(GLFW_MOUSE_BUTTON_LEFT));
        mouse.dropEdges();
        assertFalse(mouse.buttonReleased(GLFW_MOUSE_BUTTON_LEFT));
        assertFalse(mouse.rawButtonReleased(GLFW_MOUSE_BUTTON_LEFT));

        mouse.updateInputs();
        mouse.left = true;
        mouse.updateInputs();
        assertTrue(mouse.buttonPressed(GLFW_MOUSE_BUTTON_LEFT));
    }

    // The events are read at the end of a frame, the inputs of a tick computed at its start: the real scroll read
    // between two ticks is the scroll of the next one, added to the simulated one, then gone
    @Test
    void theRealScrollIsSeenByTheNextTick() {
        FakeMouse mouse = new FakeMouse();
        mouse.updateInputs();

        mouse.addRealScroll(0, 1);
        mouse.addRealScroll(0, 2);
        mouse.simulateScroll(0, -0.5f);
        mouse.updateInputs();
        assertEquals(new Vector2f(0, 2.5f), mouse.getMouseScroll());
        assertEquals(new Vector2f(0, 2.5f), mouse.getRawMouseScroll());

        mouse.updateInputs();
        assertEquals(new Vector2f(), mouse.getMouseScroll());

        // Captured: the game sees no scroll, its owner does
        mouse.setCaptured(true);
        mouse.addRealScroll(0, -1);
        mouse.updateInputs();
        assertEquals(new Vector2f(), mouse.getMouseScroll());
        assertEquals(new Vector2f(0, -1), mouse.getRawMouseScroll());
    }

    @Test
    void rawReadsFollowTheSimulation() {
        FakeMouse mouse = new FakeMouse();
        mouse.updateInputs();
        mouse.setCaptured(true);

        mouse.simulateMove(10, 20);
        mouse.simulateButton(GLFW_MOUSE_BUTTON_LEFT, 1);
        mouse.updateInputs();
        assertEquals(new Vector2f(10, 20), mouse.getRawPos());
        assertTrue(mouse.rawButtonPressed(GLFW_MOUSE_BUTTON_LEFT));

        // The real cursor moves: it takes over again
        mouse.x = 70;
        mouse.updateInputs();
        assertEquals(new Vector2f(70, 60), mouse.getRawPos());
    }

    // getState (read by the mouse bindings of the actions, InputSimple) sees a simulated button like getButton
    @Test
    void aSimulatedButtonIsSeenByTheStateOfTheActions() {
        FakeMouse mouse = new FakeMouse();
        mouse.updateInputs();
        assertFalse(mouse.getState(GLFW_MOUSE_BUTTON_RIGHT));

        mouse.simulateButton(GLFW_MOUSE_BUTTON_RIGHT, Simulation.UNTIL_RELEASE);
        mouse.updateInputs();
        assertTrue(mouse.getButton(GLFW_MOUSE_BUTTON_RIGHT));
        assertTrue(mouse.getState(GLFW_MOUSE_BUTTON_RIGHT));

        mouse.updateInputs();
        assertTrue(mouse.getState(GLFW_MOUSE_BUTTON_RIGHT), "held until released");

        // Hidden by the capture, like the real button
        mouse.setCaptured(true);
        assertFalse(mouse.getState(GLFW_MOUSE_BUTTON_RIGHT));
        mouse.setCaptured(false);

        mouse.simulateButtonRelease(GLFW_MOUSE_BUTTON_RIGHT);
        mouse.updateInputs();
        assertFalse(mouse.getState(GLFW_MOUSE_BUTTON_RIGHT));
        assertFalse(mouse.getButton(GLFW_MOUSE_BUTTON_RIGHT));

        // A button that does not exist: false, no exception
        assertFalse(mouse.getState(-1));
        assertFalse(mouse.getState(GLFW_MOUSE_BUTTON_LAST + 1));
    }

    @Test
    void theCursorIsShownWhileSomeoneNeedsIt() {
        FakeMouse mouse = new FakeMouse();
        Object menu = new Object(), console = new Object();
        assertTrue(mouse.isCursorShown());
        mouse.setCursor(false);
        assertFalse(mouse.isCursorShown());

        mouse.requestCursor(menu);
        mouse.requestCursor(console);
        mouse.requestCursor(menu);
        assertTrue(mouse.isCursorShown());
        assertFalse(mouse.getCursorState(), "the game still hides it");

        // In any order; what the game asks meanwhile is for later
        mouse.releaseCursor(menu);
        assertTrue(mouse.isCursorShown());
        mouse.setCursor(true);
        mouse.setCursor(false);
        assertTrue(mouse.isCursorShown());
        mouse.releaseCursor(console);
        assertFalse(mouse.isCursorShown());
        mouse.releaseCursor(console);

        mouse.requestCursor(menu);
        mouse.setCursor(true);
        mouse.releaseCursor(menu);
        assertTrue(mouse.isCursorShown());
    }

    // GLFW puts it back where it was hidden, far from where a look of the camera carried it
    @Test
    void theCursorShownAgainDidNotMove() {
        FakeMouse mouse = new FakeMouse();
        mouse.setCursor(false);
        mouse.x = 9000;
        mouse.updateInputs();
        mouse.updateInputs();

        mouse.x = 50;
        mouse.requestCursor(this);
        assertEquals(50, mouse.posX());
        mouse.updateInputs();
        assertEquals(50, mouse.posX());
        assertEquals(mouse.posX(), mouse.oldPosX());
        assertEquals(0, mouse.deltaX());
        assertFalse(mouse.hasInput());

        mouse.x = 60;
        mouse.updateInputs();
        assertEquals(10, mouse.deltaX());
    }

    @Test
    void theCursorShownAgainKeepsTheSimulatedOne() {
        FakeMouse mouse = new FakeMouse();
        mouse.setCursor(false);
        mouse.simulateMove(200, 100);
        mouse.updateInputs();

        mouse.x = 400;
        mouse.requestCursor(this);
        mouse.updateInputs();
        assertTrue(mouse.isCursorSimulated());
        assertEquals(200, mouse.posX());
    }
}
