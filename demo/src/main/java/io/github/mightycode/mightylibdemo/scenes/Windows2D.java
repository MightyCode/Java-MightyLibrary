package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.main.DisplaySettings;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.windows.EnginesZone;
import io.github.mightycode.mightylibdemo.scenes.windows.ModesZone;
import io.github.mightycode.mightylibdemo.scenes.windows.WindowsZone;

/**
 * The windows, the contexts and the engines of one process, zones of one world (DemoZones), a class each in
 * scenes/windows: the display modes of a window, more windows and a second context, a second engine on the same
 * thread. When the keys of the zone of the modes changed the display of the main window, it is set back as it was at
 * the launch when the scene is unloaded (a display set by the command window is not); the windows and the contexts
 * the scene opened close with it, the second engine runs on. ESCAPE goes back to the menu.
 * Check: python tools/scenario.py "scene Windows2D" wait-loaded "input key T" "input key C" "input key M" sleep:1
 * "?windows"
 */
public class Windows2D extends Scene {
    // The rectangles of the zones in the world, from left to right: {left, top, width, height}
    private static final float[] MODES = {40, 90, 900, 260};
    private static final float[] WINDOWS = {1000, 90, 900, 560};
    private static final float[] ENGINES = {1960, 90, 900, 160};

    private ModesZone modes;
    private WindowsZone windows;
    private EnginesZone engines;
    // The display of the main window at the launch, set back at the unload when the zone of the modes changed it
    private DisplaySettings launchDisplay;

    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    public void launch(String[] args) {
        launchDisplay = context().getDisplay();

        zones = DemoZones.of(this, DemoCamera.free(this));
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu (the main window as it was), closes another window",
                        demoHelp.key(ModesZone.WINDOWED) + " windowed, " + demoHelp.key(ModesZone.FULLSCREEN)
                                + " exclusive fullscreen, " + demoHelp.key(ModesZone.BORDERLESS)
                                + " borderless, in the window that has the focus (modes)",
                        demoHelp.key(ModesZone.BORDER) + " switches the border, " + demoHelp.key(ModesZone.RESIZABLE)
                                + " the resizing, " + demoHelp.key(ModesZone.RESOLUTION)
                                + " a fullscreen of 1280 x 720 or of the screen (modes)",
                        demoHelp.key(ModesZone.SECOND_WINDOW) + " opens a second window with the same keys (modes)",
                        demoHelp.key(WindowsZone.DIALOG) + " opens a modal dialog, " + demoHelp.key(WindowsZone.TOOLS)
                                + " a tool window that draws the square, " + demoHelp.key(WindowsZone.CONTEXT)
                                + " a second context (windows)",
                        demoHelp.key(EnginesZone.LAUNCH)
                                + " launches a second engine of the demo, which runs on after the scene (engines)")
                .commands("windows",
                        "window",
                        "engines");
        setClearColor(225, 225, 232, 1f);

        modes = new ModesZone(this, this::openWindow, MODES);
        windows = new WindowsZone(this, this::openWindow, WINDOWS);
        engines = new EnginesZone(ENGINES);
        zones.place("modes", MODES[0], MODES[1], MODES[2], MODES[3]);
        zones.place("windows", WINDOWS[0], WINDOWS[1], WINDOWS[2], WINDOWS[3]);
        zones.place("engines", ENGINES[0], ENGINES[1], ENGINES[2], ENGINES[3]);

        modes.launch();
        windows.launch();
        engines.launch();
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }

        modes.update();
        windows.update();
        engines.update(context().getKeyboardManager());
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        modes.display();
        windows.display();
        engines.display();
        zones.display();

        super.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        if (modes == null)
            return;

        // The windows the scene opened are closed by the engine; only the display of the main window is set back, and
        // not when it closes: the engine stops
        boolean closing = context().getWindow().wantExit() || engine().sceneManager().isExitRequested();
        if (modes.mainChanged() && !closing)
            context().setDisplay(launchDisplay);
        modes.unload();
        windows.unload();
        engines.unload();
    }
}
