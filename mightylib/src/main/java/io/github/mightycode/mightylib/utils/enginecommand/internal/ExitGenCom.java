package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.ListError;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.scenes.ISceneManager;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Option;
import org.json.JSONArray;
import org.json.JSONObject;

// Closes the target context of the engine running the command (its main one: the engine), or with --all every engine
// of the process with windows: the program ends with its last engine
public final class ExitGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "exit";
    static final String ALL = "all";

    public ExitGenCom(){
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "Close the target context properly, the engine for its main window (scenes and resources are"
                        + " unloaded); the program ends with its last engine");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.option(Option.of(ALL, "Close every engine of the process with windows, not only this one"))
                .executes(context -> context.has(ALL) ? exitAll() : exitThis());
    }

    private static CommandResult exitThis() {
        ListGeneralCommand.targetScenes().requestExit(ListError.NO_ERROR);
        return CommandResult.ok("Exiting the target context");
    }

    // Each engine with windows asked on its own main thread (its scenes are read there only), this one at once.
    // Headless engines (test kit, dedicated server) have no scenes: their owner stops them, they are only listed
    private static CommandResult exitAll() {
        Engine current = Engine.currentOrNull();
        JSONArray asked = new JSONArray();
        JSONArray headless = new JSONArray();
        for (Engine engine : MainAccess.engine().engines()) {
            if (MainAccess.engine().isHeadless(engine)) {
                headless.put(engine.name());
                continue;
            }
            asked.put(engine.name());
            if (engine == current)
                requestExit(engine);
            else
                engine.mainThread().execute(() -> requestExit(engine));
        }

        JSONObject data = new JSONObject();
        data.put("engines", asked);
        data.put("headless", headless);
        String message = "Exiting the " + asked.length() + " engine(s) with windows of the process";
        if (!headless.isEmpty())
            message += "; " + headless.length() + " headless engine(s) left to their owner";
        return CommandResult.ok(message, data);
    }

    // The scenes exist from the setup of the engine on (a task posted during it runs at its first frame)
    private static void requestExit(Engine engine) {
        ISceneManager scenes = engine.sceneManager();
        if (scenes != null)
            scenes.requestExit(ListError.NO_ERROR);
    }
}
