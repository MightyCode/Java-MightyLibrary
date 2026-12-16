package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.resources.FallbacksZone;
import io.github.mightycode.mightylibdemo.scenes.resources.LayersZone;
import io.github.mightycode.mightylibdemo.scenes.resources.LoadingZone;
import io.github.mightycode.mightylibdemo.scenes.resources.PreloadZone;
import io.github.mightycode.mightylibdemo.scenes.resources.SourcesZone;

/**
 * The resources and their loading, zones of one world (DemoZones), a class each in scenes/resources: the sources of
 * the files, a data read from several files, the fallbacks of resources that can't be used (created on B only, so
 * that the scene stays strict without it), big textures loaded while the scene runs (L) and the preload of the next
 * scene (P, then Enter). ESCAPE goes back to the menu.
 */
public class Resources2D extends Scene {
    // The rectangles of the zones in the world, from left to right: {left, top, width, height}
    private static final float[] SOURCES = {40, 90, 760, 540};
    private static final float[] LAYERS = {860, 90, 420, 400};
    private static final float[] FALLBACKS = {1340, 90, 1000, 720};
    private static final float[] LOADING = {2400, 90, 800, 520};
    private static final float[] PRELOAD = {3260, 90, 640, 200};
    // The scene preloaded by P, named from its class so that a rename follows
    private static final String NEXT = DemoScenes.RelativeName(Sprites2D.class);

    private SourcesZone sources;
    private LayersZone layers;
    private FallbacksZone fallbacks;
    private LoadingZone loading;
    private PreloadZone preload;

    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{ SourcesZone.batch(), LayersZone.batch() };
    }

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);
        String createKey = demoHelp.key(FallbacksZone.CREATE);
        String loadKey = demoHelp.key(LoadingZone.LOAD);
        String preloadKey = demoHelp.key(PreloadZone.PRELOAD);
        demoHelp.keys("ESCAPE goes back to the menu",
                        createKey + " creates the broken resources of the fallbacks zone (unknown sound: a beep), "
                                + createKey + " removes them",
                        loadKey + " loads six big textures while the scene runs, " + loadKey + " removes them",
                        preloadKey + " preloads " + NEXT + ", " + preloadKey + " cancels the preload",
                        "Enter switches to the preloaded " + NEXT)
                .commands("resources",
                        "stats",
                        "resources batch anim",
                        "?gl summary",
                        "resources sources textures/sources/replaced.png",
                        "reload LayeredTextureData hero",
                        "?resources LayeredTextureData");

        sources = new SourcesZone(SOURCES);
        layers = new LayersZone(LAYERS);
        fallbacks = new FallbacksZone(this, FALLBACKS);
        loading = new LoadingZone(this, LOADING);
        // Only built: its batches are loaded, not its objects
        preload = new PreloadZone(this, PRELOAD, NEXT, () -> {
            Sprites2D next = new Sprites2D();
            return new PreloadZone.Next(next, next.getInvolvedBatch());
        });

        // The places of the zones declared in DemoScenes: Page Down and Page Up frame them
        zones = DemoZones.of(this, DemoCamera.free(this));
        place("sources", SOURCES);
        place("layers", LAYERS);
        place("fallbacks", FALLBACKS);
        place("loading", LOADING);
        place("preload", PRELOAD);
        setClearColor(225, 225, 232, 1f);

        sources.launch(resources().sources());
        layers.launch(resources(), glResources());
        fallbacks.launch();
        loading.launch();
        preload.launch(sceneManager());
    }

    /** The big textures of the zone loading sent to the GPU, out of LoadingZone.TEXTURE_COUNT. */
    int loadedTextures() {
        return loading.readyCount();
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
        loading.update();
        // Last: Enter may set the next scene
        preload.update();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        sources.display();
        layers.display();
        fallbacks.display();
        loading.display();
        preload.display();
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
            loading.unload();
            preload.unload();
        }
    }
}
