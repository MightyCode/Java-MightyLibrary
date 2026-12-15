package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.tweaks.InspectorZone;
import io.github.mightycode.mightylibdemo.scenes.tweaks.ValuesZone;

/**
 * Tweakable values in game, two zones of one world (DemoZones), a class each in scenes/tweaks: a square whose values
 * are global tweaks saved in data/tweaks.txt, and bouncing squares with their groups of values, monitors and buttons,
 * for the inspector of the tweaks (command tweak window). Change them with the command tweak in the console (key left
 * of 1, debug mode). ESCAPE goes back to the menu; F1 opens the help, which the tweak demo:tweaks.show_help hides.
 */
public class Tweaks2D extends Scene {
    // The rectangles of the zones in the world: {left, top, width, height}
    private static final float[] VALUES = {40, 90, 900, 560};
    private static final float[] INSPECTOR = {1000, 90, 1000, 500};

    private ValuesZone values;
    private InspectorZone inspector;

    private DemoHelp help;
    private DemoZones zones;

    @Override
    public void launch(String[] args) {
        help = DemoHelp.of(this)
                .keys("ESCAPE goes back to the menu",
                        "In the inspector window: choose a node in the hierarchy, fold, search, drag the sliders, "
                                + "press the buttons")
                .commands("tweak list demo:tweaks",
                        "tweak set demo:tweaks.speed 600",
                        "tweak set demo:tweaks.motion circle",
                        "tweak set demo:tweaks.color #ff8800",
                        "tweak set mover.label Hello",
                        "tweak set demo:tweaks.show_help false",
                        "tweak reset --all",
                        "tweak changes",
                        "tweak window",
                        "tweak tree entities",
                        "tweak press entities.mover#2.freeze",
                        "tweak press level.reload");

        // The places of the zones declared in DemoScenes: Page Down, Page Up and the command zone frame them
        zones = DemoZones.of(this, DemoCamera.free(this));
        zones.place("values", VALUES[0], VALUES[1], VALUES[2], VALUES[3])
                .place("inspector", INSPECTOR[0], INSPECTOR[1], INSPECTOR[2], INSPECTOR[3]);
        setClearColor(225, 225, 232, 1f);

        values = new ValuesZone(VALUES);
        values.launch();
        inspector = new InspectorZone(INSPECTOR);
        inspector.launch();
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }

        float seconds = GameTime.DeltaTime();
        values.update(seconds);
        inspector.update(seconds);
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        values.display();
        inspector.display();
        zones.display();

        super.display();
        if (ValuesZone.ShowHelp())
            help.display();

        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        values.unload();
        inspector.unload();
    }
}
