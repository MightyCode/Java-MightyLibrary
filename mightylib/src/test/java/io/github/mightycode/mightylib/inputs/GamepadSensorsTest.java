package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisGamepadGyro;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Motion sensors: the samples of a tick summed, on and off at the source, simulation, the gyroscope as an axis
class GamepadSensorsTest {
    // The registry is shared by the whole JVM : identifiers unique to this class
    private static final InputAxis AIM_ANY = InputAxis.of("test_gamepad_sensors:aim_any");
    private static final InputAxis AIM_SECOND = InputAxis.of("test_gamepad_sensors:aim_second");
    private static final InputRegistry REGISTRY = TestInputs.Registry(AIM_ANY, AIM_SECOND);
    private static final float EPSILON = 1e-5f;
    private static final long MS = 1_000_000L;

    private FakeGamepadSource source;
    private GamepadManager manager;

    @BeforeEach
    void setUp() {
        source = new FakeGamepadSource();
        manager = new GamepadManager(source);
        manager.init();
    }

    private Gamepad plugWithSensors(int slot) {
        source.capabilities.put(slot, IGamepadSource.CAP_GYRO | IGamepadSource.CAP_ACCEL);
        source.plug(slot, true);
        manager.updateInputs(0.016f, true);
        return manager.getGamepad(slot);
    }

    @Test
    void theAngleOfATickIsTheSumOfItsSamples() {
        GamepadSensorSamples samples = new GamepadSensorSamples();
        // 200 samples per second: the first one counts 5 ms
        samples.reset(200);
        samples.addGyro(1000 * MS, 1, 0, 0);
        samples.addGyro(1004 * MS, 2, 0, 0);
        samples.addGyro(1010 * MS, -1, 0.5f, 0);
        samples.addAccel(0, -9.8f, 0);

        float[] gyro = new float[3];
        float[] angle = new float[3];
        float[] accel = new float[3];
        samples.take(gyro, angle, accel);
        // 1 x 0.005 + 2 x 0.004 - 1 x 0.006
        assertEquals(0.007f, angle[0], EPSILON);
        assertEquals(0.003f, angle[1], EPSILON);
        // The last speed and acceleration
        assertEquals(-1, gyro[0], EPSILON);
        assertEquals(-9.8f, accel[1], EPSILON);

        // No sample since: no angle, the last speed kept
        samples.take(gyro, angle, accel);
        assertEquals(0, angle[0]);
        assertEquals(-1, gyro[0], EPSILON);

        // A gap (pad asleep) is not a rotation: the first interval
        samples.addGyro(5000 * MS, 1, 0, 0);
        samples.take(gyro, angle, accel);
        assertEquals(0.005f, angle[0], EPSILON);
    }

    @Test
    void noSampleAllocates() {
        GamepadSensorSamples samples = new GamepadSensorSamples();
        samples.reset(1000);
        float[] gyro = new float[3];
        float[] angle = new float[3];
        float[] accel = new float[3];
        long[] time = {0};
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                time[0] += MS;
                samples.addGyro(time[0], 0.1f, 0.2f, 0.3f);
                samples.addAccel(0, -9.8f, 0);
            }
            samples.take(gyro, angle, accel);
        }, 4000);
    }

    @Test
    void offSensorsGiveZeroAndAreNotRead() {
        Gamepad gamepad = plugWithSensors(0);
        source.sensorValues.put(0, new float[]{1, 2, 3, 0.1f, 0.2f, 0.3f, 0, -9.8f, 0});
        manager.updateInputs(0.016f, true);

        assertTrue(gamepad.hasSensor(EGamepadSensor.GYRO));
        assertFalse(gamepad.isSensorsEnabled());
        assertEquals(0, source.sensorReads);
        assertTrue(source.sensorSwitches.isEmpty());
        assertEquals(new Vector3f(), gamepad.getGyro(new Vector3f()));
    }

    @Test
    void onSensorsAreReadEachTick() {
        Gamepad gamepad = plugWithSensors(0);
        source.sensorValues.put(0, new float[]{1, 2, 3, 0.1f, 0.2f, 0.3f, 0, -9.8f, 0});
        gamepad.setSensorsEnabled(true);
        manager.updateInputs(0.016f, true);

        assertEquals(List.of("0 true"), source.sensorSwitches);
        assertEquals(new Vector3f(1, 2, 3), gamepad.getGyro(new Vector3f()));
        assertEquals(0.2f, gamepad.getGyroDelta(EGyroAxis.YAW), EPSILON);
        assertEquals(-9.8f, gamepad.getAccel(new Vector3f()).y, EPSILON);

        gamepad.setSensorsEnabled(false);
        manager.updateInputs(0.016f, true);
        assertEquals(List.of("0 true", "0 false"), source.sensorSwitches);
        assertEquals(0, gamepad.getGyroDelta(EGyroAxis.YAW));
    }

    @Test
    void theSwitchOfTheManagerReachesThePadsConnectedLater() {
        manager.setSensorsEnabled(true);
        assertTrue(manager.isSensorsEnabled());
        Gamepad gamepad = plugWithSensors(3);
        manager.updateInputs(0.016f, true);

        assertTrue(gamepad.isSensorsEnabled());
        assertEquals(List.of("3 true"), source.sensorSwitches);

        // Reconnected: turned on again at the source
        source.unplug(3);
        manager.updateInputs(0.016f, true);
        source.plug(3, true);
        manager.updateInputs(0.016f, true);
        assertEquals(List.of("3 true", "3 true"), source.sensorSwitches);
    }

    @Test
    void aPadWithoutSensorsIsNotAsked() {
        source.plug(0, true);
        manager.updateInputs(0.016f, true);
        Gamepad gamepad = manager.getGamepad(0);
        gamepad.setSensorsEnabled(true);
        manager.updateInputs(0.016f, true);

        assertFalse(gamepad.hasSensor(EGamepadSensor.GYRO));
        assertTrue(source.sensorSwitches.isEmpty());
        assertEquals(0, source.sensorReads);
    }

    @Test
    void theSimulationGivesTheSpeedAndItsAngleForSomeTicks() {
        Gamepad gamepad = manager.connectVirtual();
        manager.updateInputs(0.1f, true);
        assertTrue(gamepad.hasSensor(EGamepadSensor.GYRO));

        gamepad.simulateGyro(0, 2, 0, 2);
        gamepad.simulateAccel(0, -9.8f, 0, 1);
        manager.updateInputs(0.1f, true);
        assertEquals(0.2f, gamepad.getGyroDelta(EGyroAxis.YAW), EPSILON);
        assertEquals(2, gamepad.getGyro(new Vector3f()).y, EPSILON);
        assertEquals(-9.8f, gamepad.getAccel(new Vector3f()).y, EPSILON);

        manager.updateInputs(0.05f, true);
        assertEquals(0.1f, gamepad.getGyroDelta(EGyroAxis.YAW), EPSILON);
        assertEquals(0, gamepad.getAccel(new Vector3f()).y);
        manager.updateInputs(0.1f, true);
        assertEquals(0, gamepad.getGyroDelta(EGyroAxis.YAW));

        assertThrows(IllegalArgumentException.class, () -> gamepad.simulateGyro(0, 0, 0, 0));
    }

    @Test
    void theGyroscopeAsAnAxis() {
        Gamepad first = manager.connectVirtual();
        Gamepad second = manager.connectVirtual();
        manager.updateInputs(0.1f, true);
        InputManager inputs = new InputManager(null, null, manager, REGISTRY);
        inputs.init(new ActionInput[0], new AxisInput[]{
                new AxisInput(AIM_ANY, new AxisGamepadGyro(EGyroAxis.YAW, 100)),
                new AxisInput(AIM_SECOND, new AxisGamepadGyro(EGyroAxis.PITCH, -10, 1)),
        });

        first.simulateGyro(0, -1, 0, 1);
        second.simulateGyro(3, 0.5f, 0, 1);
        manager.updateInputs(0.1f, true);
        // Any pad: the angle farthest from 0 (-0.1 rad), times the scale
        assertEquals(-10, inputs.getAxis(AIM_ANY), EPSILON);
        // The second player only, its sign changed by the scale
        assertEquals(-3, inputs.getAxis(AIM_SECOND), EPSILON);

        assertThrows(IllegalArgumentException.class, () -> new AxisGamepadGyro(null, 1));
        assertThrows(IllegalArgumentException.class, () -> new AxisGamepadGyro(EGyroAxis.ROLL, Float.NaN));
    }
}
