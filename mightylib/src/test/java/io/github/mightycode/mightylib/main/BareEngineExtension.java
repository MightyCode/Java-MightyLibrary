package io.github.mightycode.mightylib.main;

import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Binds an engine that is not started to the thread of each test, for the tests of code that reads the engine of the
 * thread without needing a started one (the counters of a 2D batch or of the GL state cache, without GL): a fresh
 * engine for each test.
 */
public final class BareEngineExtension implements BeforeEachCallback, AfterEachCallback {
    private static final ExtensionContext.Namespace NAMESPACE = ExtensionContext.Namespace.create(BareEngineExtension.class);

    @Override
    public void beforeEach(ExtensionContext context) {
        context.getStore(NAMESPACE).put(Engine.ThreadBinding.class, Engine.bind(new Engine(new EngineConfig())));
    }

    @Override
    public void afterEach(ExtensionContext context) {
        Engine.ThreadBinding binding = context.getStore(NAMESPACE).remove(Engine.ThreadBinding.class,
                Engine.ThreadBinding.class);
        if (binding != null)
            binding.close();
    }
}
