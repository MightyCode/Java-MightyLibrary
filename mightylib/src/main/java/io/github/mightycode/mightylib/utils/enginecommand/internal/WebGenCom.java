package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The HTTP debug server of the engine of the command (DebugHttpServer): started on demand, its address with its token
// for a browser of this computer, its pages; debug mode only
public final class WebGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "web";

    public WebGenCom() {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "Debug pages in a browser of this computer (the tweaks...): starts the HTTP debug server and gives its "
                        + "address with its token");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("Start the server when it is not, give its address", context -> start())
                .then(literal("stop", "Stop the server: the pages open lose it")
                        .executes("Stop the server", context -> stop()))
                .then(literal("pages", "The pages of the server: web/<page>/index.html of the resources (engine, "
                        + "game, mods)")
                        .executes("List the pages", context -> pages()));
    }

    private static CommandResult start() {
        Engine engine = Engine.current();
        boolean running = MainAccess.engine().webServer(engine) != null;
        DebugHttpServer server;
        try {
            server = MainAccess.engine().startWebServer(engine);
        } catch (IllegalStateException e) {
            return CommandResult.error(e.getMessage());
        }
        List<String> names = server.pages().names();
        JSONObject data = new JSONObject()
                .put("url", server.url())
                .put("port", server.port())
                .put("pages", new JSONArray(names));
        StringBuilder message = new StringBuilder(running ? "HTTP debug server running: " : "HTTP debug server started: ")
                .append(server.url());
        for (String name : names)
            message.append("\n  ").append(name).append(": http://127.0.0.1:").append(server.port()).append('/')
                    .append(name).append("/?token=").append(server.token());
        return CommandResult.ok(message.toString(), data);
    }

    private static CommandResult stop() {
        boolean stopped = MainAccess.engine().stopWebServer(Engine.current());
        return CommandResult.ok(stopped ? "HTTP debug server stopped" : "The HTTP debug server is not running",
                new JSONObject().put("stopped", stopped));
    }

    private static CommandResult pages() {
        DebugHttpServer server = MainAccess.engine().webServer(Engine.current());
        if (server == null)
            return CommandResult.ok("The HTTP debug server is not running (web)", new JSONObject().put("running", false)
                    .put("pages", new JSONArray()));
        List<String> names = server.pages().names();
        return CommandResult.ok(names.isEmpty() ? "No page" : String.join("\n", names),
                new JSONObject().put("running", true).put("pages", new JSONArray(names)));
    }
}
