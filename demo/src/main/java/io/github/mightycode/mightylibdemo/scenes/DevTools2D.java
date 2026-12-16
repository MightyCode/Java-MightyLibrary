package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.SceneArguments;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.devtools.ArgumentsZone;
import io.github.mightycode.mightylibdemo.scenes.devtools.CommandsZone;
import io.github.mightycode.mightylibdemo.scenes.devtools.ConsoleFeedZone;
import io.github.mightycode.mightylibdemo.scenes.devtools.DebugDrawZone;
import io.github.mightycode.mightylibdemo.scenes.devtools.ScreenshotZone;

/**
 * The development tools, five zones of one world (DemoZones), a class each in scenes/devtools: a command of the scene
 * (spawn), a feed of the console (feed, F), the arguments of the scene (SceneArguments), the debug drawings of the
 * view, and the screenshots of the window or of a frame of the world. ESCAPE goes back to the menu.
 */
public class DevTools2D extends Scene {
    static final SceneArguments ARGUMENTS = SceneArguments.create()
            .optional("lines", Arguments.integer(1, 9), "Number of lines written, 1 by default")
            .optional("scene", Arguments.oneOf(DemoScenes::Names), "A scene of the demo whose description is shown");

    // The rectangles of the zones in the world, from left to right: {left, top, width, height}
    private static final float[] COMMANDS = {40, 90, 560, 440};
    private static final float[] CONSOLE = {660, 90, 560, 160};
    private static final float[] ARGUMENTS_RECT = {1280, 90, 620, 440};
    private static final float[] DEBUG_DRAW = {1960, 90, 860, 520};
    private static final float[] SCREENSHOT = {2880, 90, 900, 540};

    private CommandsZone commands;
    private ConsoleFeedZone console;
    private ArgumentsZone arguments;
    private DebugDrawZone debugDrawing;
    private ScreenshotZone screenshot;

    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    public void init(String[] args) {
        commands = new CommandsZone(this, COMMANDS);
        console = new ConsoleFeedZone(this, CONSOLE);
        arguments = new ArgumentsZone(ARGUMENTS_RECT, ARGUMENTS.usage(), DemoScenes::Description);
        debugDrawing = new DebugDrawZone(this, DEBUG_DRAW);
        screenshot = new ScreenshotZone(this, SCREENSHOT);

        // Added in init: during the loading they answer "Scene still loading"
        addCommand(commands.command());
        addCommand(console.command());
    }

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu",
                        demoHelp.key(DebugDrawZone.LINE) + " held draws a line",
                        demoHelp.key(DebugDrawZone.CIRCLE) + " draws a circle for 120 frames",
                        demoHelp.key(DebugDrawZone.RECTANGLE) + " adds a rectangle, kept until removed",
                        demoHelp.key(ScreenshotZone.WINDOW) + " saves the whole window",
                        demoHelp.key(ScreenshotZone.REGION) + " saves the region of the yellow frame at half its size",
                        demoHelp.key(ConsoleFeedZone.FEED) + " starts or stops the console feed",
                        "Tab completes the words in the console")
                .commands("spawn 3 --color red",
                        "feed 250",
                        "debugdraw",
                        "scene DevTools2D 3 menu2d",
                        "scene DevTools2D 12 (refused before the scene changes)");

        // The places of the zones declared in DemoScenes: Page Down, Page Up and the command zone frame them
        zones = DemoZones.of(this, DemoCamera.free(this));
        place("commands", COMMANDS);
        place("console", CONSOLE);
        place("arguments", ARGUMENTS_RECT);
        place("debugdraw", DEBUG_DRAW);
        place("screenshot", SCREENSHOT);
        setClearColor(225, 225, 232, 1f);

        commands.launch();
        console.launch();
        arguments.launch(args);
        debugDrawing.launch();
        screenshot.launch();
    }

    private void place(String name, float[] rect) {
        zones.place(name, rect[0], rect[1], rect[2], rect[3]);
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }

        console.update();
        debugDrawing.update();
        screenshot.update();
    }

    @Override
    public void display() {
        // On the virtual scene: the region of the yellow frame is computed from its image in the window
        setVirtualScene();
        clear();

        commands.display();
        console.display();
        arguments.display();
        debugDrawing.display();
        screenshot.display();
        zones.display();

        super.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        commands.unload();
        console.unload();
        arguments.unload();
        debugDrawing.unload();
        screenshot.unload();
    }
}
