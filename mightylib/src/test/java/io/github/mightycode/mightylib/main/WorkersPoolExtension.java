package io.github.mightycode.mightylib.main;

import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Registered for every test class of the library (src/test/resources, autodetection): after the class, the pool of
 * workers it made without engine (at its first use, or by WorkersTestAccess.ensureThreads) is stopped, so that the
 * next engine of the JVM starts its own pool of its maxThreads (Workers.start reports a pool of another size). No
 * engine outlives its test class in this module: their shutdown already stopped the pool.
 */
public final class WorkersPoolExtension implements AfterAllCallback {
    @Override
    public void afterAll(ExtensionContext context) {
        if (Workers.getThreadCount() > 0)
            WorkersTestAccess.stop();
    }
}
