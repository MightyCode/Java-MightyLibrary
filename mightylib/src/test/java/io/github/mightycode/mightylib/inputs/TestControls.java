package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EnginePluginTestAccess;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.internal.OptionsAccess;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.InputsSection;
import io.github.mightycode.mightylib.registry.Registrations;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.stream.Collectors;

// Shortcuts of the tests of the inputs the player chooses
final class TestControls {
    static final InputGroup KEYBOARD = InputGroup.of(InputScheme.KEYBOARD_MOUSE);
    static final InputGroup GAMEPADS = InputGroup.GAMEPADS;

    private TestControls() {}

    static IPlugin plugin(String namespace, Consumer<InputsSection> inputs) {
        return new IPlugin() {
            @Override
            public String namespace() { return namespace; }

            @Override
            public void register(EngineRegistry registry) { inputs.accept(registry.inputs()); }
        };
    }

    // With the actions of the engine, for a player without console
    static Registrations collect(IPlugin... plugins) {
        return EngineRegistry.Collect(EnginePluginTestAccess.plugin(false), List.of(plugins));
    }

    // As a new run of the engine of the thread: only the files of the folder remain from the previous one
    static EngineOptions options(Registrations registrations, Path folder, ManualExecutor workers) {
        workers.runAll();
        return OptionsAccess.options().create(Engine.current(), registrations.options(), registrations.optionOrder(),
                registrations.optionPages(), PlayerDataTestAccess.withExecutor(folder, workers), true, List.of());
    }

    static List<String> texts(List<IAction> entries) {
        return entries.stream().map(Bindings::format).collect(Collectors.toList());
    }

    // The messages of this level and of this thread while the code runs
    static List<String> logged(ELogLevel level, Runnable code) {
        Thread thread = Thread.currentThread();
        List<String> messages = new CopyOnWriteArrayList<>();
        ILogListener listener = (LogEntry entry) -> {
            if (entry.level() == level && Thread.currentThread() == thread)
                messages.add(entry.message());
        };
        Logger.AddListener(listener);
        try {
            code.run();
        } finally {
            Logger.RemoveListener(listener);
        }
        return messages;
    }
}
