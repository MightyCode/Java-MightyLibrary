package io.github.mightycode.mightylib.main.internal;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputRegistry;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The modules of the engine for the scripts (its plugin registers them as a game registers its own): log, input,
 * entities. One instance per engine: the actions met and the lists of the results are kept here (main thread).
 */
public final class EngineScriptModules {
    // The actions of the scripts by the integer of their identifier
    private final Map<Integer, InputAction> actions = new HashMap<>();
    // The entities of the last result of a query (cleared at each query)
    private final List<Entity> found = new ArrayList<>();
    // The inputs the module input reads: those of the current view, unless a test gives its own
    private final Supplier<IInputManager> inputs;

    private EngineScriptModules(Supplier<IInputManager> inputs) {
        this.inputs = inputs;
    }

    public static void Register(ScriptingSection scripting) {
        Register(scripting, EngineScriptModules::ViewInputs);
    }

    /** @param inputs what the module input reads, null when there is none here */
    public static void Register(ScriptingSection scripting, Supplier<IInputManager> inputs) {
        new EngineScriptModules(inputs).register(scripting);
    }

    private void register(ScriptingSection scripting) {
        ScriptSignature message = ScriptSignature.of("").argument("message", EScriptType.STRING);
        scripting.module("log")
                .function("debug", Described(message, "A line of the log at DEBUG (scripts), with the line of the "
                        + "script and its entity; nothing built when DEBUG is off"), call -> log(call, ELogLevel.DEBUG))
                .function("info", Described(message, "A line of the log at INFO (scripts), with the line of the "
                        + "script and its entity"), call -> log(call, ELogLevel.INFO))
                .function("warn", Described(message, "A line of the log at WARNING (scripts): a value of the game "
                        + "that is not expected"), call -> log(call, ELogLevel.WARNING))
                .function("error", Described(message, "A line of the log at ERROR (scripts): a bug; the script "
                        + "goes on"), call -> log(call, ELogLevel.ERROR));

        ScriptSignature action = ScriptSignature.of("").argument("action", EScriptType.SYMBOL);
        scripting.module("input")
                .function("held", Described(action, "The action is held (its full identifier: \"game:jump\")")
                        .returns("held", EScriptType.BOOLEAN), call -> call.result(inputs().getState(action(call))))
                .function("pressed", Described(action, "The action began this tick").returns("pressed",
                        EScriptType.BOOLEAN), call -> call.result(inputs().inputPressed(action(call))))
                .function("released", Described(action, "The action ended this tick").returns("released",
                        EScriptType.BOOLEAN), call -> call.result(inputs().inputReleased(action(call))));

        scripting.module("entities")
                .function("find", ScriptSignature.of("The entity of this name in the world of the calling entity, "
                                + "nil for none").argument("name", EScriptType.SYMBOL)
                                .returnsOptional("entity", EScriptType.ENTITY),
                        call -> ScriptComponent.result(call, world(call).find(call.service()
                                .symbolName(call.symbol(0)))))
                .function("byScript", ScriptSignature.of("The entities of a script (its name: \"mechanisms/lever\") "
                                + "in the world of the calling entity, in their order of addition")
                                .argument("script", EScriptType.SYMBOL).returns("entities", EScriptType.ENTITIES),
                        this::byScript)
                .function("findIn", ScriptSignature.of("The entities whose box overlaps the area (units), in the "
                                + "world of the calling entity, in their order of addition")
                                .argument("x", EScriptType.NUMBER).argument("y", EScriptType.NUMBER)
                                .argument("width", EScriptType.NUMBER).argument("height", EScriptType.NUMBER)
                                .returns("entities", EScriptType.ENTITIES),
                        call -> {
                            world(call).findIn((float) call.number(0), (float) call.number(1),
                                    (float) call.number(2), (float) call.number(3), found);
                            ScriptComponent.results(call, found);
                            found.clear();
                        });
    }

    // The same arguments, another description
    private static ScriptSignature Described(ScriptSignature arguments, String description) {
        ScriptSignature described = ScriptSignature.of(description);
        for (ScriptSignature.Parameter parameter : arguments.arguments())
            described = described.argument(parameter.name(), parameter.type());
        return described;
    }

    // Log

    private static void log(IHostCall call, ELogLevel level) {
        if (!Logger.isEnabled(level, Logger.CATEGORY_SCRIPTS))
            return;
        Entity caller = ScriptComponent.callingEntity(call);
        String line = call.where() + (caller == null ? "" : caller + ": ") + call.string(0);
        switch (level) {
            case DEBUG:
                Logger.Debug(Logger.CATEGORY_SCRIPTS, line);
                break;
            case WARNING:
                Logger.Warn(Logger.CATEGORY_SCRIPTS, line);
                break;
            case ERROR:
                Logger.Error(Logger.CATEGORY_SCRIPTS, line);
                break;
            default:
                Logger.Info(Logger.CATEGORY_SCRIPTS, line);
                break;
        }
    }

    // Input

    private IInputManager inputs() {
        IInputManager manager = inputs.get();
        if (manager == null)
            throw new ScriptException("input: no view here (the scripts of a scene read its inputs)");
        return manager;
    }

    private static IInputManager ViewInputs() {
        IView view = Views.currentOrNull();
        return view == null || view.context() == null ? null : view.context().getInputManager();
    }

    // The action of the identifier, known by the inputs of the project: refused at the line of the script else
    private InputAction action(IHostCall call) {
        int symbol = call.symbol(0);
        InputAction known = actions.get(symbol);
        if (known != null)
            return known;
        String name = call.service().symbolName(symbol);
        InputAction made;
        try {
            made = InputAction.of(name);
        } catch (IllegalArgumentException e) {
            throw new ScriptException("input: the action ->" + name + "<- is not an identifier (\"game:jump\")");
        }
        InputRegistry declared = inputs().registry();
        if (declared != null && !declared.isDeclared(made))
            throw new ScriptException("input: unknown action " + name + " (an action of the project, its full "
                    + "identifier)");
        actions.put(symbol, made);
        return made;
    }

    // Entities

    private static EntityWorld world(IHostCall call) {
        Entity caller = ScriptComponent.callingEntity(call);
        EntityWorld world = caller == null ? null : caller.world();
        if (world == null)
            throw new ScriptException("no entity world here: the module entities is called from a script of an "
                    + "entity, in its world");
        return world;
    }

    private void byScript(IHostCall call) {
        EntityWorld world = world(call);
        String script = call.service().symbolName(call.symbol(0));
        List<Entity> entities = world.entities();
        for (int index = 0; index < entities.size(); ++index) {
            ScriptComponent component = entities.get(index).component(ScriptComponent.class);
            if (component != null && component.script().equals(script))
                found.add(entities.get(index));
        }
        ScriptComponent.results(call, found);
        found.clear();
    }
}
