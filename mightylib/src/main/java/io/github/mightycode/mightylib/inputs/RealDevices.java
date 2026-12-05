package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;

/*
 * Whether the real devices (keyboard, mouse, gamepads) reach the engine bound to the thread. Ignored by the engines of
 * the test kit: their tests only see the simulated inputs, whatever the person at the machine does meanwhile. Without
 * engine, the real devices count.
 */
final class RealDevices {
    private RealDevices() {}

    static boolean isIgnored() {
        Engine engine = Engine.currentOrNull();
        return engine != null && MainAccess.engine().isRealDevicesIgnored(engine);
    }
}
