package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import org.joml.Vector2f;

/**
 * The hot reload of the scripts (scripts/demo/reloadmover.lua, reloadspawner.lua): movers driven by their script go
 * right and left. Edit the file of the mover and save it while the scene runs: the movers keep their place and their
 * fields, and run the new code from their next update (onReload). The script declares its values (tweaks.declare:
 * speed, width, mode), a monitor and a button, changed by the command tweak or its window; the spawner declares the
 * command demo:addmover. A file broken by the edit keeps the previous version (a WARNING with its line).
 */
public class LuaReload2D extends Scene {
    private static final float PIXELS_PER_UNIT = 16f;
    private static final String MOVER = "demo/reloadmover";
    private static final int MOVERS = 3;

    private EntityWorld world;
    private RectangleRenderer box;
    // The place of the rectangle of a mover, pixels: no allocation per frame
    private final Vector2f place = new Vector2f();
    private Text help;
    private Text status;
    private String statusShown = "";

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"luareload"};
    }

    @Override
    public void launch(String[] args) {
        DemoCamera.free(this);
        setClearColor(20, 24, 32, 1f);
        camera2D().setPixelsPerUnit(PIXELS_PER_UNIT);
        camera2D().setPos(-2f, -10f);

        world = new EntityWorld("luareload");
        for (int index = 0; index < MOVERS; ++index) {
            Entity mover = new Entity("mover").setBox(0, index * 1.5f, 1, 1);
            mover.add(new ScriptComponent(MOVER));
            world.add(mover);
        }
        // Makes the movers the command demo:addmover asks for, below the first ones
        Entity spawner = new Entity("spawner").setBox(0, 5, 0, 0);
        spawner.add(new ScriptComponent("demo/reloadspawner"));
        world.add(spawner);

        // One rectangle drawn at each mover (those made by the spawner have no sprite of their own)
        box = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        box.setReferenceDirection(EDirection.LeftUp);
        box.setColorMode(new Color4f(0.4f, 0.8f, 0.9f, 1f));
        box.setSizePix(PIXELS_PER_UNIT, PIXELS_PER_UNIT);

        Color4f white = new Color4f(1f, 1f, 1f, 1f);
        help = new Text();
        help.setReferenceCamera(screenCamera2D());
        help.setFontSize(20).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setColor(white)
                .setPosition(new Vector2f(20, 20))
                .setText("Hot reload of the scripts: edit resources/scripts/demo/reloadmover.lua and save it, the "
                        + "movers keep their place\nand run the new code (onReload, a line of the log). A broken "
                        + "file keeps the previous version (WARNING).\nTweaks of the script: tweak list script.demo"
                        + ".reloadmover, tweak set script.demo.reloadmover.speed 12, tweak window\nCommands: "
                        + "addmover 3, lua reload --all, lua reload demo/reloadmover --restart, lua info\n"
                        + "ZQSD / arrows, right drag, wheel: camera   ESC: menu");
        status = new Text();
        status.setReferenceCamera(screenCamera2D());
        status.setFontSize(18).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setColor(white)
                .setPosition(new Vector2f(20, 150));
    }

    @Override
    public void update() {
        super.update();
        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            sceneManager().setNewScene(new MenuScene(), new String[]{});
            return;
        }
        world.update(GameTime.DeltaTime());

        String text = describe();
        if (!text.equals(statusShown)) {
            statusShown = text;
            status.setText(text);
        }
    }

    private String describe() {
        int movers = 0;
        int disabled = 0;
        String failure = null;
        for (Entity entity : world.entities()) {
            ScriptComponent script = entity.component(ScriptComponent.class);
            if (script == null || !MOVER.equals(script.script()))
                continue;
            ++movers;
            if (script.isDisabled()) {
                ++disabled;
                failure = script.failure();
            }
        }
        ScriptData data = resources().getResource(ScriptData.class, MOVER);
        StringBuilder text = new StringBuilder();
        text.append("Movers: ").append(movers).append(", disabled: ").append(disabled)
                .append("\nVersion of the script: ").append(data == null ? "-" : data.getVersion());
        if (failure != null)
            text.append("\nDisabled: ").append(failure);
        return text.toString();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        for (Entity entity : world.entities()) {
            ScriptComponent script = entity.component(ScriptComponent.class);
            if (script == null || !MOVER.equals(script.script()))
                continue;
            box.setPosition(place.set(entity.x() * PIXELS_PER_UNIT, entity.y() * PIXELS_PER_UNIT));
            box.display();
        }
        help.display();
        status.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        if (world != null) {
            world.clear();
            world.unregister();
        }
        if (box != null)
            box.unload();
        if (help != null)
            help.unload();
        if (status != null)
            status.unload();
    }
}
