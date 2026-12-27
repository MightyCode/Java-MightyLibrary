package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.inputs.IInputSource;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputManager;
import io.github.mightycode.mightylib.inputs.InputRegistry;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.inputs.TestInputs;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import org.joml.Vector2f;

import java.util.LinkedHashMap;
import java.util.Map;

// Actions whose state is set by the tests of the interface, and a mouse placed by them: no window, no GL
final class FakeActions {
    static final class Key implements IAction {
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

        void down() {
            pressed = true;
            held = true;
        }

        void up() {
            released = held;
            held = false;
        }
    }

    static final class Mouse extends MouseManager {
        private float x = -1000, y = -1000, oldX = -1000, oldY = -1000;
        // Notches of the tick, up above 0
        float wheel;

        void move(float x, float y) {
            this.x = x;
            this.y = y;
        }

        @Override
        public float posX() {
            return x;
        }

        @Override
        public float posY() {
            return y;
        }

        @Override
        public Vector2f getMouseScroll(Vector2f destination) {
            return destination.set(0, wheel);
        }

        @Override
        public float oldPosX() {
            return oldX;
        }

        @Override
        public float oldPosY() {
            return oldY;
        }
    }

    final InputManager inputs;
    final Mouse mouse = new Mouse();
    private final Map<InputAction, Key> keys = new LinkedHashMap<>();

    FakeActions(InputAction... actions) {
        InputRegistry registry = TestInputs.Registry((Object[]) actions);
        inputs = TestInputs.Manager(registry);
        ActionInput[] bindings = new ActionInput[actions.length];
        for (int i = 0; i < actions.length; ++i) {
            Key key = new Key();
            keys.put(actions[i], key);
            bindings[i] = new ActionInput(actions[i], key);
        }
        inputs.init(bindings);
    }

    Key key(InputAction action) {
        return keys.get(action);
    }

    // What is pressed and released lasts one tick, the mouse is at rest until it is moved again
    void endTick() {
        for (Key key : keys.values()) {
            key.pressed = false;
            key.released = false;
        }
        mouse.oldX = mouse.x;
        mouse.oldY = mouse.y;
        mouse.wheel = 0;
    }
}
