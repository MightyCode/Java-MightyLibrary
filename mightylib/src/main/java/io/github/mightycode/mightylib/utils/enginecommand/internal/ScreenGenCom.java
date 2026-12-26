package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.ISceneManager;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.scenes.screen.ScreenRegistry;
import io.github.mightycode.mightylib.scenes.screen.ScreenStack;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandCondition;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

/** The screens over the current scene (Scene.screens): what is open, a registered one opened, the top one closed. */
public final class ScreenGenCom extends BaseCommand {
    static final String COMMAND_NAME = "screen";

    // Null: the current scene is still loading, or there is none
    private final Supplier<ScreenStack> stack;
    private final Supplier<ScreenRegistry> screens;
    private final boolean needsWindow;

    ScreenGenCom() {
        this(ScreenGenCom::stackOfScene, () -> Views.engine().screens(), true);
    }

    /** The command and its test without engine read the same code; needsWindow: refused without window. */
    public ScreenGenCom(Supplier<ScreenStack> stack, Supplier<ScreenRegistry> screens, boolean needsWindow) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The screens open over the current scene (pause, menus): list, open, close");
        this.stack = stack;
        this.screens = screens;
        this.needsWindow = needsWindow;
    }

    private static ScreenStack stackOfScene() {
        ISceneManager scenes = ListGeneralCommand.targetScenes();
        Scene scene = scenes.getCurrentScene();
        return scene == null || scenes.isCurrentSceneLoading() ? null : scene.screens();
    }

    @Override
    protected void syntax(CommandNode root) {
        if (needsWindow)
            root.requires(CommandCondition.window());
        root.executes("The open screens, from the top to the bottom", context -> withStack(ScreenGenCom::describe))
                .then(literal("open").then(argument("name", suggest(() -> screens.get().completions()),
                        "A registered screen: its identifier (game:options) or its path alone when no other screen has"
                                + " it (options), case ignored")
                        .executes("Open a registered screen over the others",
                                context -> withStack(open -> open(open, context.get("name"))))))
                .then(literal("close").executes("Close the screen on top", context -> withStack(ScreenGenCom::closeTop))
                        .then(literal("all").executes("Close every screen",
                                context -> withStack(ScreenGenCom::closeAll))));
    }

    private interface IOnStack {
        CommandResult run(ScreenStack stack);
    }

    private CommandResult withStack(IOnStack action) {
        ScreenStack current = stack.get();
        if (current == null)
            return CommandResult.error("No scene, or it is still loading: its screens open once it is loaded");

        return action.run(current);
    }

    private CommandResult open(ScreenStack stack, String name) {
        List<ScreenRegistry.Entry> matches = screens.get().match(name);
        if (matches.isEmpty())
            return CommandResult.error("Unknown screen ->" + name + "<-: give the identifier or the path of a screen"
                    + " registered by a plugin (registry.screens())");
        if (matches.size() > 1)
            return CommandResult.error("Ambiguous screen ->" + name + "<-, give its identifier: " + matches.stream()
                    .map(ScreenRegistry.Entry::toString).collect(Collectors.joining(", ")));

        Identifier identifier = matches.get(0).identifier();
        Screen screen;
        try {
            screen = stack.open(matches.get(0).create());
        } catch (RuntimeException e) {
            Logger.LogException("The screen " + identifier + " can't be opened", e);
            return CommandResult.error("Can't open " + identifier + ": " + e);
        }
        return CommandResult.ok("Opening " + identifier, new JSONObject().put("screen", json(screen)));
    }

    private static CommandResult closeTop(ScreenStack stack) {
        Screen top = stack.top();
        if (top == null)
            return nothingOpen();

        top.close();
        return CommandResult.ok("Closing " + name(top), new JSONObject().put("screen", json(top)));
    }

    private static CommandResult closeAll(ScreenStack stack) {
        List<Screen> open = stack.screens();
        if (open.isEmpty())
            return nothingOpen();

        stack.closeAll();
        return CommandResult.ok("Closing " + count(open.size()), new JSONObject().put("count", open.size()));
    }

    private static CommandResult nothingOpen() { return CommandResult.error("No screen is open"); }

    private static String count(int screens) { return screens == 1 ? "1 screen" : screens + " screens"; }

    private static CommandResult describe(ScreenStack stack) {
        List<Screen> open = stack.screens();
        JSONArray list = new JSONArray();
        StringBuilder message = new StringBuilder(open.isEmpty() ? "No screen is open" : count(open.size()));
        for (int i = open.size() - 1; i >= 0; --i) {
            Screen screen = open.get(i);
            list.put(json(screen));
            message.append("\n").append(name(screen));
            if (screen instanceof MenuScreen && !((MenuScreen) screen).title().isEmpty())
                message.append(" \"").append(((MenuScreen) screen).title()).append("\"");
            if (!screen.isLaunched())
                message.append(", loading");
            if (screen.isPausingGame())
                message.append(", pauses the game");
            if (screen.isHidingBelow())
                message.append(", hides those below");
        }
        return CommandResult.ok(message.toString(), new JSONObject().put("screens", list));
    }

    private static String name(Screen screen) {
        return screen.identifier() != null ? screen.identifier().toString() : screen.getClass().getSimpleName();
    }

    private static JSONObject json(Screen screen) {
        JSONObject json = new JSONObject()
                .put("id", screen.identifier() == null ? JSONObject.NULL : screen.identifier().toString())
                .put("class", screen.getClass().getName())
                .put("launched", screen.isLaunched())
                .put("pausesGame", screen.isPausingGame())
                .put("hidesBelow", screen.isHidingBelow())
                .put("closesOnBack", screen.isClosingOnBack());
        if (screen instanceof MenuScreen)
            json.put("title", ((MenuScreen) screen).title()).put("message", ((MenuScreen) screen).message());
        return json;
    }
}
