package io.github.mightycode.mightylib.test;

import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Closes the engine kept for the scene tests of the run before each test: a test of the process (the end of GLFW with
 * its last engine) starts without it. The next scene test starts a new one. Its shutdown is checked as usual.
 */
public final class KeptEngineClosed implements BeforeEachCallback {
    @Override
    public void beforeEach(ExtensionContext context) {
        MightySceneExtension.CloseKept(context);
    }
}
