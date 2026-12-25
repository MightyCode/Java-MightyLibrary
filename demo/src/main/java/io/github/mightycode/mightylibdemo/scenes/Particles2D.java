package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.main.TextPlate;
import io.github.mightycode.mightylibdemo.main.WorldView;
import io.github.mightycode.mightylibdemo.scenes.particles.AmbientZone;
import io.github.mightycode.mightylibdemo.scenes.particles.BurstsZone;
import io.github.mightycode.mightylibdemo.scenes.particles.CodeZone;
import io.github.mightycode.mightylibdemo.scenes.particles.GridZone;
import io.github.mightycode.mightylibdemo.scenes.particles.MarksZone;
import org.joml.Vector2f;

import java.util.Locale;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_X;

/**
 * The 2D particles, zones of one world (DemoZones), each made by its class of the package particles. The effects are
 * files (resources/particles, read again when they change) but the one of the zone code. The particles of a world of
 * entities serve every zone but code, which has its own. P pauses their clock, not the camera.
 * Check: python tools/scenario.py "scene Particles2D" wait-loaded "?particles" "?gl summary" "zone marks"
 */
public class Particles2D extends Scene {
    public static final int EXPLODE = GLFW_KEY_X;
    public static final int PAUSE = GLFW_KEY_P;

    // The rectangles of the zones in the world: {left, top, width, height}
    private static final float[] AMBIENT = {40, 90, 600, 360};
    private static final float[] BURSTS = {680, 90, 600, 360};
    private static final float[] GRID = {40, 510, 600, 360};
    private static final float[] MARKS = {680, 510, 600, 360};
    private static final float[] CODE = {1320, 90, 600, 360};

    // The zone ambient in the dark, the others in plain light
    private static final Color4f DARK = new Color4f(0.08f, 0.08f, 0.13f, 1f);
    private static final Color4f PLAIN = new Color4f(1f, 1f, 1f, 1f);

    private Clock clock;
    private EntityWorld world;
    private AmbientZone ambient;
    private BurstsZone bursts;
    private GridZone grid;
    private MarksZone marks;
    private CodeZone code;
    private final WorldView worldView = new WorldView();
    private boolean dark;

    private TextPlate plate;
    private Text status;
    private float statusTimer;
    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"particles", "anim"};
    }

    @Override
    public void launch(String[] args) {
        setClearColor(0.05f, 0.05f, 0.08f, 1f);
        zones = DemoZones.of(this, DemoCamera.free(this)).titlesOnPlates();
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu",
                        "The left click plays an impact there",
                        demoHelp.key(EXPLODE) + " plays the explosion (bursts)",
                        demoHelp.key(PAUSE) + " pauses the particles")
                .commands("particles", "particles burst demoExplosion 960 300", "stats", "light off",
                        "batch cull show on");

        clock = engine().time().game().child();
        world = new EntityWorld("particles").setClock(clock);
        io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D lighting = enableLighting2D();
        lighting.setAmbient(DARK);
        dark = true;

        ambient = new AmbientZone(AMBIENT);
        ambient.launch(world.particles(), lighting, effect("demoAmbient"));
        bursts = new BurstsZone(BURSTS);
        bursts.launch(world.particles(), effect("demoImpact"), effect("demoExplosion"));
        grid = new GridZone(GRID);
        grid.launch(world.particles(), effect("demoRain"));
        marks = new MarksZone(MARKS);
        marks.launch(world, effect("demoTracks"), effect("demoDebris"));
        code = new CodeZone(CODE);
        code.launch(clock);
        place("ambient", AMBIENT);
        place("bursts", BURSTS);
        place("grid", GRID);
        place("marks", MARKS);
        place("code", CODE);

        plate = new TextPlate(screenCamera2D());
        status = new Text();
        status.setReferenceCamera(screenCamera2D());
        status.setFontSize(16).setReference(EDirection.Up).setAlignment(ETextAlignment.Center)
                .setPosition(new Vector2f(640, 685));
    }

    private ParticleEffectData effect(String name) {
        return resources().getResource(ParticleEffectData.class, name);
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
        if (keyboard.keyPressed(EXPLODE))
            bursts.explode();
        if (keyboard.keyPressed(PAUSE)) {
            if (clock.isPaused())
                clock.resume();
            else
                clock.pause();
        }
        if (context().getInputManager().inputPressed(ActionId.LEFT_CLICK))
            bursts.impact(camera2D().transformPosition(context().getMouseManager().pos()));

        worldView.read(camera2D());
        Vector2f center = worldView.center();
        boolean inAmbient = center.x < AMBIENT[0] + AMBIENT[2] && center.y < AMBIENT[1] + AMBIENT[3];
        if (inAmbient != dark) {
            dark = inAmbient;
            lighting2D().setAmbient(dark ? DARK : PLAIN);
        }

        float seconds = clock.delta();
        ambient.update(seconds);
        bursts.update(seconds);
        marks.update(seconds);
        world.update();
        code.update();

        statusTimer -= GameTime.DeltaTime();
        if (statusTimer <= 0) {
            statusTimer = 0.5f;
            io.github.mightycode.mightylib.graphics.particles.Particles2D particles = world.particles();
            status.setText(String.format(Locale.ROOT, "%salive %d (code %d)   drawn %d   groups %d   streams %d   "
                            + "refused %d   step %.3f ms", clock.isPaused() ? "paused   " : "", particles.aliveCount(),
                    code.aliveCount(), particles.drawnCount(), particles.poolCount(), particles.streamCount(),
                    particles.refusedCount(), particles.simulationNanos() / 1e6));
        }
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        ambient.display();
        bursts.display();
        grid.display();
        marks.display();
        // The entities and the particles of every zone but code, by layer
        world.draw();
        code.display();
        zones.display();

        plate.display(status);
        super.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        if (world != null) {
            world.clear();
            world.unregister();
        }
        if (ambient != null)
            ambient.unload();
        if (bursts != null)
            bursts.unload();
        if (grid != null)
            grid.unload();
        if (marks != null)
            marks.unload();
        if (code != null)
            code.unload();
        if (plate != null)
            plate.unload();
        if (status != null)
            status.unload();
    }
}
