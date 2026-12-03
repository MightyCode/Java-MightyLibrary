package io.github.mightycode.mightylib.main;

import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Registered for every test class of the library (src/test/resources, autodetection): after the class, the pool of
 * workers its code made without a running engine (code without engine, engines bound but not started) is stopped, so
 * that each test class starts without pool. No engine outlives its test class in this module: the last one to stop
 * already stopped the pool.
 */
public final class WorkersPoolExtension implements AfterAllCallback {
    @Override
    public void afterAll(ExtensionContext context) {
        if (Workers.ThreadCount() > 0)
            WorkersTestAccess.stop();
    }
}
