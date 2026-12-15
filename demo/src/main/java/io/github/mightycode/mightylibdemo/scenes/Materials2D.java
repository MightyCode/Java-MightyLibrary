package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.materials.BlendZone;
import io.github.mightycode.mightylibdemo.scenes.materials.ColorsZone;
import io.github.mightycode.mightylibdemo.scenes.materials.CustomZone;
import io.github.mightycode.mightylibdemo.scenes.materials.DefinesZone;
import io.github.mightycode.mightylibdemo.scenes.materials.GridZone;
import io.github.mightycode.mightylibdemo.scenes.materials.MeshZone;
import org.joml.Vector2f;
import org.json.JSONObject;

/**
 * What is under the renderers, zones of one world (DemoZones), a class each in scenes/materials: a Material shared
 * by a grid of sprites, renderer values over a shared material, a Mesh drawn by two renderers, the five blend modes,
 * custom renderers on a custom shader with the depth test, and the defines of the shaders. The counters on the screen
 * are those of the command stats; gl materials lists what is shared. The global define the zone defines set is
 * removed when the scene is unloaded. ESCAPE goes back to the menu.
 * Check: python tools/scenario.py "scene Materials2D" wait-loaded "zone defines" "input key I" "?shaders"
 */
public class Materials2D extends Scene {
    // The rectangles of the zones in the world: {left, top, width, height}
    private static final float[] GRID = {40, 90, 620, 420};
    private static final float[] COLORS = {700, 90, 440, 160};
    private static final float[] MESH = {700, 290, 440, 210};
    private static final float[] BLEND = {1180, 90, 620, 280};
    private static final float[] CUSTOM = {40, 550, 620, 420};
    private static final float[] DEFINES = {700, 550, 560, 420};

    private GridZone grid;
    private ColorsZone colors;
    private MeshZone mesh;
    private BlendZone blend;
    private CustomZone custom;
    private DefinesZone defines;

    private Text counters;
    private float counterTimer;

    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    public void launch(String[] args) {
        zones = DemoZones.of(this, DemoCamera.free(this));
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu",
                        demoHelp.key(GridZone.TEXTURE) + " changes the texture of the material of the grid, "
                                + demoHelp.key(GridZone.BLEND) + " its blend mode (grid)",
                        demoHelp.key(CustomZone.DEPTH) + " switches the depth test of the stars (custom)",
                        demoHelp.key(DefinesZone.INVERT_KEY)
                                + " sets or removes a global define that inverts the colors (defines)")
                .commands("stats",
                        "gl materials",
                        "shaders");
        setClearColor(225, 225, 232, 1f);

        grid = new GridZone(GRID);
        colors = new ColorsZone(COLORS);
        mesh = new MeshZone(MESH);
        blend = new BlendZone(BLEND);
        custom = new CustomZone(CUSTOM);
        defines = new DefinesZone(engine().shaders(), DEFINES);
        place("grid", GRID);
        place("colors", COLORS);
        place("mesh", MESH);
        place("blend", BLEND);
        place("custom", CUSTOM);
        place("defines", DEFINES);

        grid.launch();
        colors.launch();
        mesh.launch();
        blend.launch();
        custom.launch();
        defines.launch();

        counters = new Text();
        counters.setReferenceCamera(screenCamera2D());
        counters.setFontSize(16)
                .setReference(EDirection.Up)
                .setAlignment(ETextAlignment.Center)
                .setPosition(new Vector2f(640, 680));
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

        KeyboardManager keyboard = context().getKeyboardManager();
        grid.update(keyboard);
        custom.update(keyboard);
        defines.update(keyboard);

        counterTimer -= GameTime.DeltaTime();
        if (counterTimer <= 0) {
            counterTimer = 0.5f;
            JSONObject stats = engine().stats().toJson();
            counters.setText("draw calls " + stats.optDouble("drawCallsPerFrame") + "   program binds "
                    + stats.optDouble("programBindsPerFrame") + "   texture binds "
                    + stats.optDouble("textureBindsPerFrame") + "   GL changes "
                    + stats.optDouble("glStateChangesPerFrame") + " (skipped "
                    + stats.optDouble("glStateChangesSkippedPerFrame") + ")");
        }
    }

    @Override
    public void display() {
        clear();

        grid.display();
        colors.display();
        mesh.display();
        blend.display();
        custom.display();
        defines.display();
        zones.display();

        counters.display();

        super.display();
        demoHelp.display();
    }

    @Override
    public void unload() {
        super.unload();

        if (grid == null)
            return;

        // The materials and the meshes are freed with their last renderer; the global define of the zone defines is
        // removed if it set it
        grid.unload();
        colors.unload();
        mesh.unload();
        blend.unload();
        custom.unload();
        defines.unload();
        if (counters != null)
            counters.unload();
    }
}
