package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisGamepad;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.mouse;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.stick;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The devices recorded at each tick, written, read and replayed in other managers: these answer the same thing
class DeviceFrameTest {
    private static final InputAction FIRE = InputAction.of("test_frame:fire");
    private static final InputAction JUMP = InputAction.of("test_frame:jump");
    private static final InputAxis MOVE = InputAxis.of("test_frame:move");
    private static final InputRegistry REGISTRY = TestInputs.Registry(FIRE, JUMP, MOVE);
    private static final int[] KEYS = { GLFW_KEY_SPACE, GLFW_KEY_ENTER, GLFW_KEY_A, GLFW_KEY_LEFT_SHIFT };

    // One set of devices and their managers
    private static final class Rig {
        final FakeGamepadSource source = new FakeGamepadSource();
        final GamepadManager gamepads = new GamepadManager(source);
        final KeyboardManager keyboard = new KeyboardManager();
        final FakeMouse mouse = new FakeMouse();
        final InputManager inputs =
                new InputManager(keyboard, mouse, new InputPlayers(REGISTRY, gamepads), REGISTRY);

        Rig() {
            gamepads.init();
            inputs.init(new ActionInput[]{
                    new ActionInput(FIRE, any(key(GLFW_KEY_SPACE), button(Gamepad.BUTTON_SOUTH),
                            stick(Gamepad.AXIS_RIGHT_TRIGGER, InputGamepadAxis.POSITIVE))),
                    new ActionInput(JUMP, any(key(GLFW_KEY_ENTER), mouse(GLFW_MOUSE_BUTTON_LEFT)))
            }, new AxisInput[]{ new AxisInput(MOVE, new AxisGamepad(Gamepad.AXIS_LEFT_X)) });
            tick();
        }

        void tick() {
            gamepads.updateInputs();
            inputs.updateInputs();
        }

        DeviceFrame frame() {
            DeviceFrame frame = new DeviceFrame();
            InputsAccess.devices().capture(inputs, true, frame);
            return frame;
        }

        // What a game can read
        String state() {
            StringBuilder state = new StringBuilder();
            for (int key : KEYS)
                state.append(keyboard.getKeyState(key)).append(keyboard.keyPressed(key)).append(' ');
            state.append(keyboard.getKeyEvents()).append(keyboard.getTypedText()).append('\n')
                 .append(mouse.getState(GLFW_MOUSE_BUTTON_LEFT)).append(' ')
                 .append(mouse.pos().x).append(',').append(mouse.pos().y).append(' ')
                 .append(mouse.getMouseScroll()).append('\n');
            for (int player = 0; player < 3; ++player) {
                IPlayerInputs of = inputs.player(player);
                state.append(player).append(' ').append(of.getState(FIRE)).append(of.inputPressed(FIRE))
                     .append(of.getState(JUMP)).append(of.inputReleased(JUMP)).append(of.getAxis(MOVE)).append('\n');
            }
            for (Gamepad gamepad : gamepads.getConnectedGamepads()) {
                state.append(gamepad.getId()).append(gamepad.getName()).append(gamepad.getGuid())
                     .append(gamepad.getType()).append(gamepad.getPlayer());
                for (int button = 0; button < Gamepad.BUTTONS; ++button)
                    state.append(gamepad.getButton(button) ? '1' : '0');
                for (int axis = 0; axis < Gamepad.AXES; ++axis)
                    state.append(' ').append(gamepad.getAxis(axis));
                state.append(gamepad.getGyro(new Vector3f())).append('\n');
            }
            return state.toString();
        }
    }

    private Rig played;

    @BeforeEach
    void setUp() {
        played = new Rig();
    }

    // One thing done at random on the devices, real or simulated
    private void play(Random random) {
        switch (random.nextInt(11)) {
            case 0: played.keyboard.simulateKey(KEYS[random.nextInt(KEYS.length)], 1 + random.nextInt(4)); break;
            case 1: played.keyboard.simulateText("é" + (char) ('a' + random.nextInt(26))); break;
            case 2: played.mouse.x = random.nextInt(300); break;
            case 3: played.mouse.left = !played.mouse.left; break;
            case 4: played.mouse.simulateScroll(0, random.nextInt(3) - 1); break;
            case 5: played.inputs.player(random.nextInt(2)).simulatePress(FIRE, 1 + random.nextInt(3)); break;
            case 6: played.inputs.player(2).simulateAxis(MOVE, random.nextFloat() * 2 - 1, 2); break;
            case 7:
                if (played.source.buttons.containsKey(1))
                    played.source.unplug(1);
                else
                    played.source.plug(1, true);
                break;
            default:
                if (played.source.buttons.containsKey(1)) {
                    played.source.buttons.get(1)[random.nextInt(Gamepad.BUTTONS)] = random.nextBoolean();
                    played.source.axes.get(1)[random.nextInt(Gamepad.AXES)] = random.nextFloat();
                }
                break;
        }
    }

    @ParameterizedTest
    @ValueSource(longs = { 1, 2, 3, 4, 5, 6, 7, 8 })
    void theSameTicksOnOtherManagers(long seed) throws IOException {
        Random random = new Random(seed);
        for (int tick = 0; tick < 60; ++tick) {
            play(random);
            played.tick();
        }

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        DeviceFrame current = played.frame();
        DeviceFrame previous = new DeviceFrame();
        current.writeStart(out);
        List<String> states = new ArrayList<>();
        for (int tick = 0; tick < 200; ++tick) {
            play(random);
            played.tick();
            // The two same frames again and again, as the recorder does
            DeviceFrame before = current;
            current = previous;
            previous = before;
            InputsAccess.devices().capture(played.inputs, random.nextBoolean(), current);
            current.write(out, previous);
            states.add(played.state());
        }

        Rig other = new Rig();
        // What happens on the devices of the replay changes nothing
        other.source.plug(1, true);
        other.source.plug(3, true);
        other.keyboard.simulateKey(GLFW_KEY_SPACE, 50);
        other.mouse.left = true;
        other.tick();

        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        DeviceFrame read = new DeviceFrame();
        read.readStart(in);
        InputsAccess.devices().start(other.inputs, read);
        for (int tick = 0; tick < states.size(); ++tick) {
            read.read(in);
            InputsAccess.devices().replay(other.inputs, read);
            other.tick();
            assertEquals(states.get(tick), other.state(), "tick " + tick);
        }

        assertEquals(-1, in.read());

        // The devices again
        InputsAccess.devices().replay(other.inputs, null);
        other.mouse.left = false;
        other.tick();
        other.tick();
        assertFalse(other.mouse.getState(GLFW_MOUSE_BUTTON_LEFT));
        assertEquals(List.of(1, 3), ids(other.gamepads));
    }

    private static List<Integer> ids(GamepadManager gamepads) {
        List<Integer> ids = new ArrayList<>();
        for (Gamepad gamepad : gamepads.getConnectedGamepads())
            ids.add(gamepad.getId());
        return ids;
    }

    // A tick without anything new costs a few bytes: minutes of play stay in memory
    @Test
    void anIdleTickIsSmall() throws IOException {
        played.source.plug(1, true);
        played.tick();
        DeviceFrame first = played.frame();
        played.tick();
        DeviceFrame second = played.frame();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        second.write(new DataOutputStream(bytes), first);
        assertTrue(bytes.size() <= 12, "bytes of an idle tick: " + bytes.size() + " " + Arrays.toString(bytes.toByteArray()));
    }

    @Test
    void aReplayDoesNotHearTheRealKeys() {
        DeviceFrame quiet = played.frame();
        InputsAccess.devices().start(played.inputs, quiet);
        played.keyboard.simulateKey(GLFW_KEY_SPACE, 5);
        InputsAccess.devices().replay(played.inputs, quiet);
        played.tick();
        assertFalse(played.keyboard.getKeyState(GLFW_KEY_SPACE));
        assertFalse(InputsAccess.devices().isRealKeyDown(played.inputs, GLFW_KEY_ESCAPE));
    }
}
