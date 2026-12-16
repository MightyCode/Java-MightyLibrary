package io.github.mightycode.mightylib.inputs;

import java.util.Arrays;

/*
 * The sensor samples of one gamepad received since the last tick (SDL sends each one with its time): the last speed of
 * the gyroscope, the angle turned (sum of speed x interval over every sample, so that no rotation is lost whatever the
 * rate of the pad and of the engine) and the last acceleration. No library call nor allocation per sample: tested
 * alone.
 */
final class GamepadSensorSamples {
    // Longest interval counted for one sample: a gap (sensors just turned on, pause of the pad) is not a rotation
    static final float MAX_INTERVAL = 0.1f;

    private final float[] gyro = new float[3];
    private final float[] angle = new float[3];
    private final float[] accel = new float[3];
    // Time of the previous sample of the gyroscope, -1 before the first one
    private long previousGyroNs = -1;
    // Interval of the first sample: 1 / the rate of the sensor, 0 when unknown
    private float firstInterval;

    // Back to nothing: the sensors turned on (rate of the gyroscope in samples per second, 0 when unknown) or off
    void reset(float gyroRate) {
        Arrays.fill(gyro, 0);
        Arrays.fill(angle, 0);
        Arrays.fill(accel, 0);
        previousGyroNs = -1;
        firstInterval = gyroRate > 0 ? Math.min(MAX_INTERVAL, 1 / gyroRate) : 0;
    }

    void addGyro(long timestampNs, float x, float y, float z) {
        float interval = previousGyroNs < 0 ? firstInterval : (timestampNs - previousGyroNs) / 1e9f;
        if (interval < 0 || interval > MAX_INTERVAL)
            interval = firstInterval;
        previousGyroNs = timestampNs;

        gyro[0] = x;
        gyro[1] = y;
        gyro[2] = z;
        angle[0] += x * interval;
        angle[1] += y * interval;
        angle[2] += z * interval;
    }

    void addAccel(float x, float y, float z) {
        accel[0] = x;
        accel[1] = y;
        accel[2] = z;
    }

    // Copies the values of the tick; the angle starts again from 0
    void take(float[] gyroOut, float[] angleOut, float[] accelOut) {
        System.arraycopy(gyro, 0, gyroOut, 0, 3);
        System.arraycopy(angle, 0, angleOut, 0, 3);
        System.arraycopy(accel, 0, accelOut, 0, 3);
        Arrays.fill(angle, 0);
    }
}
