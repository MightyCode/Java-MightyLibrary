package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.resources.FallbacksZone;
import io.github.mightycode.mightylibdemo.scenes.resources.LayersZone;
import io.github.mightycode.mightylibdemo.scenes.resources.SourcesZone;

/**
 * The resources and their loading, zones of one world (DemoZones), a class each in scenes/resources: the sources of
 * the files, a data read from several files, the fallbacks of resources that can't be used (created on B only, so
 * that the scene stays strict without it). ESCAPE goes back to the menu.
 */
public class Resources2D extends Scene {
    // The rectangles of the zones in the world, from left to right: {left, top, width, height}
    private static final float[] SOURCES = {40, 90, 760, 540};
    private static final float[] LAYERS = {860, 90, 420, 400};
    private static final float[] FALLBACKS = {1340, 90, 1000, 720};

    private SourcesZone sources;
    private LayersZone layers;
    private FallbacksZone fallbacks;

    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{ SourcesZone.batch(), LayersZone.batch() };
    }

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .keys("ESCAPE goes back to the menu",
                        "B creates the broken resources of the fallbacks zone (unknown sound: a beep), B removes them")
                .commands("resources",
                        "?gl summary",
                        "resources sources textures/sources/replaced.png",
                        "reload LayeredTextureData hero",
                        "?resources LayeredTextureData");

        sources = new SourcesZone(SOURCES);
        layers = new LayersZone(LAYERS);
        fallbacks = new FallbacksZone(this, FALLBACKS);

        // The places of the zones declared in DemoScenes: Page Down and Page Up frame them
        zones = DemoZones.of(this, DemoCamera.free(this));
        place("sources", SOURCES);
        place("layers", LAYERS);
        place("fallbacks", FALLBACKS);
        setClearColor(225, 225, 232, 1f);

        sources.launch(resources().sources());
        layers.launch(resources(), glResources());
        fallbacks.launch();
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

        fallbacks.update();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        sources.display();
        layers.display();
        fallbacks.display();
        zones.display();

        super.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        if (sources != null) {
            sources.unload();
            layers.unload();
            fallbacks.unload();
        }
    }
}
