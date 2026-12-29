package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.utils.EngineStats;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scripting.IScriptService;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.BounceCounterService;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.main.WorldView;
import io.github.mightycode.mightylibdemo.scenes.luascripts.FactoryZone;
import io.github.mightycode.mightylibdemo.scenes.luascripts.LuaOrbits;
import org.joml.Vector2f;

import java.util.Locale;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_F;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_K;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_L;

/**
 * Scripts in Lua, in two zones. Orbits: the squares are placed at each tick by the function position(index, time) of the script
 * scripts/demo/orbits.lua (two values returned), which requires scripts/demo/shapes.lua and calls demo.bounce(index),
 * a function of Java the plugin of the demo registers, each time a square starts a new turn. F calls a script that
 * fails, L one that never ends (stopped by the budget of instructions of a call): the error is shown and logged, the
 * scene goes on. The status shows the calls in each direction and the time spent in Lua per tick, and the memory of
 * the state. Factory (FactoryZone): a workshop of Tiled whose machines are scripts drawn by repeated tiles and whose
 * steam fills objects of the map; K pulls its lever, that opens a door even out of the view. ESCAPE goes back to the
 * menu.
 * Check: python tools/scenario.py "scene LuaScripts2D" wait-loaded "?lua info" "?lua eval 1 + 1" "zone factory"
 * "input key K" "?particles" "?gl summary" "leakcheck LuaScripts2D"
 */
public class LuaScripts2D extends Scene {
    private static final float SIDE = 26f;
    // Seconds between two writings of the status
    private static final float STATUS_PERIOD = 0.25f;

    // The box of the largest orbit, its squares included
    private static final float ORBITS_WIDTH = 2 * 340 + SIDE;
    private static final float ORBITS_HEIGHT = 2 * 204 + SIDE;

    private static final String CAPTION = "Lua scripts: scripts/demo/orbits.lua gives the position of each square at "
            + "each tick";

    private LuaOrbits orbits;
    private BounceCounterService bounces;
    private RectangleRenderer square;
    private Text caption;
    private Text status;
    private String statusShown = "";
    private float statusAge = STATUS_PERIOD;
    private final WorldView worldView = new WorldView();

    private final Color4f[] colors = new Color4f[LuaOrbits.COUNT];
    private final Vector2f center = new Vector2f();
    private final Vector2f corner = new Vector2f();

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{LuaOrbits.BATCH};
    }

    private DemoHelp demoHelp;
    private DemoZones zones;
    private FactoryZone factory;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);
        demoHelp.keys(demoHelp.key(GLFW_KEY_F) + " calls a script that fails",
                        demoHelp.key(GLFW_KEY_L) + " calls a script that never ends, stopped by the budget of "
                                + "instructions of a call (tweak scripting.budget)",
                        demoHelp.key(GLFW_KEY_K) + " pulls the lever: the door slides into its walls (factory)")
                .commands("lua info",
                        "lua eval",
                        "lua gc",
                        "reload ScriptData demo/orbits",
                        "particles");

        zones = DemoZones.of(this, DemoCamera.free(this)).titlesOnPlates();
        setClearColor(0.08f, 0.09f, 0.13f);
        center.set(context().getWindow().getInfo().getVirtualSizeRef()).mul(0.5f);

        orbits = new LuaOrbits(engine());
        bounces = engine().service(BounceCounterService.KEY);

        zones.place("orbits", center.x - ORBITS_WIDTH / 2, center.y - ORBITS_HEIGHT / 2, ORBITS_WIDTH, ORBITS_HEIGHT);
        float factoryX = center.x + ORBITS_WIDTH;
        float factoryY = center.y - FactoryZone.HEIGHT / 2;
        factory = new FactoryZone(resources().getResource(TileMap.class, FactoryZone.MAP), factoryX, factoryY);
        factory.follow(camera2D());
        zones.place("factory", factoryX, factoryY, FactoryZone.WIDTH, FactoryZone.HEIGHT)
                .status("factory", factory::status);

        square = new RectangleRenderer("colorShape2D");
        for (int index = 0; index < colors.length; ++index) {
            float part = index / (float) (colors.length - 1);
            colors[index] = new Color4f(1f - 0.7f * part, 0.45f + 0.4f * part, 0.3f + 0.7f * part, 1f);
        }

        caption = new Text();
        caption.setReferenceCamera(screenCamera2D());
        caption.setFontSize(20).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(20, 20)).setColor(new Color4f(0.9f, 0.9f, 0.9f, 1f)).setText(CAPTION);
        status = new Text();
        status.setReferenceCamera(screenCamera2D());
        status.setFontSize(20).setReference(EDirection.LeftDown).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(20, context().getWindow().getInfo().getVirtualSizeRef().y - 20))
                .setColor(new Color4f(1f, 0.85f, 0.3f, 1f)).setText(" ");
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }

        if (context().getKeyboardManager().keyPressed(GLFW_KEY_F))
            orbits.runFaulty();
        if (context().getKeyboardManager().keyPressed(GLFW_KEY_L))
            orbits.runForever();
        if (context().getKeyboardManager().keyPressed(GLFW_KEY_K))
            factory.pullLever();

        factory.world().update();
        orbits.tick(GameTime.DeltaTime());

        statusAge += GameTime.DeltaTime();
        if (statusAge >= STATUS_PERIOD) {
            statusAge = 0;
            String text = statusText();
            if (!text.equals(statusShown)) {
                statusShown = text;
                status.setText(text);
            }
        }
    }

    private String statusText() {
        IScriptService scripts = engine().scripting();
        EngineStats stats = engine().stats();
        String state = scripts.available()
                ? String.format(Locale.ROOT, "%s, state of %d KB   per tick: %.1f calls Java -> Lua, %.1f calls "
                        + "Lua -> Java, %.3f ms in Lua", scripts.language(), scripts.memoryBytes() / 1024,
                        stats.getScriptCallsPerTick(), stats.getHostCallsPerTick(), stats.getScriptMsPerTick())
                : "No script runs in this engine";
        String turns = "Turns counted by demo.bounce: " + bounces.total()
                + (bounces.total() == 0 ? "" : " (last: square " + bounces.lastIndex() + ")")
                + (orbits.isRunning() ? "" : "   demo/orbits does not run: see the log");
        String errors = orbits.errors() == 0 ? "No script error"
                : orbits.errors() + " script error(s), last: " + orbits.lastError();
        return state + "\n" + turns + "\n" + errors;
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        square.setSizePix(SIDE, SIDE);
        for (int index = 0; index < LuaOrbits.COUNT; ++index) {
            square.setColorMode(colors[index]);
            square.setPosition(corner.set(center.x + orbits.x(index) - SIDE / 2, center.y + orbits.y(index) - SIDE / 2));
            square.display();
        }

        factory.world().draw();
        zones.display();

        // The texts of the orbits, only over them
        worldView.read(camera2D());
        if (worldView.center().x < center.x + ORBITS_WIDTH / 2) {
            caption.display();
            status.display();
        }

        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        // Not launched: the scene was left during its loading
        if (orbits == null)
            return;
        orbits.close();
        factory.close();
        square.unload();
        caption.unload();
        status.unload();
    }
}
