package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.pathfinding.PathsZone;
import io.github.mightycode.mightylibdemo.scenes.pathfinding.ReducedZone;
import org.joml.Vector2f;

/**
 * The graphs of a grid of walls, zones of one world (DemoZones), a class each in scenes/pathfinding: the shortest path
 * by Dijkstra or A*, and the graph reduced to its intersections. The mouse acts on the grid under it; the free camera
 * drags with the middle button, the right one moving the end of the path. ESCAPE goes back to the menu.
 * Check: python tools/scenario.py "scene Pathfinding2D" wait-loaded "?zone" "zone reduced" "?camera"
 */
public class Pathfinding2D extends Scene {
    // The rectangles of the zones in the world, from left to right with a gap of 60: {left, top, width, height}
    private static final float[] PATHS = {40, 90, PathsZone.ZONE_WIDTH, PathsZone.ZONE_HEIGHT};
    private static final float[] REDUCED = {PATHS[0] + PathsZone.ZONE_WIDTH + 60, 90, PathsZone.ZONE_WIDTH,
            PathsZone.ZONE_HEIGHT};

    private PathsZone paths;
    private ReducedZone reduced;

    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    public void launch(String[] args) {
        // The right button moves the end of the path: the camera drags with the middle one
        zones = DemoZones.of(this, DemoCamera.free(this, ActionId.MIDDLE_CLICK));
        demoHelp = DemoHelp.of(this)
                .keys("ESCAPE goes back to the menu",
                        "Left click paints or erases walls, drag to go on (paths and reduced)",
                        "Shift + left click moves the start of the path (paths)",
                        "Right click moves the end of the path (paths)");
        setClearColor(225, 225, 232, 1f);
        context().getMouseManager().setCursor(true);

        paths = new PathsZone(this, PATHS);
        reduced = new ReducedZone(REDUCED);
        zones.place("paths", PATHS[0], PATHS[1], PATHS[2], PATHS[3]);
        zones.place("reduced", REDUCED[0], REDUCED[1], REDUCED[2], REDUCED[3]);

        paths.launch();
        reduced.launch();
    }

    @Override
    public void update() {
        super.update();

        IInputManager input = context().getInputManager();
        if (input.inputPressed(ActionId.ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }

        // The mouse in the world: each zone acts when it is over its grid. The selector of paths is fixed on the
        // screen, over any grid: a click on it is not one on the cell under it
        Vector2f mouse = camera2D().transformPosition(context().getMouseManager().pos());
        paths.update(input, mouse);
        reduced.update(input, mouse, paths.selectorClicked());
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        paths.display();
        reduced.display();
        zones.display();

        super.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        if (paths != null) {
            paths.unload();
            reduced.unload();
        }
    }
}
