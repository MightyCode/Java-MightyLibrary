package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import org.joml.Vector2f;

import java.util.List;

/**
 * Entities written only in Lua (scripts/demo/anim*.lua), their animations included: a lever whose animation is
 * declared by its script (components.animation), played on K (self.animation:play), a spark made at a point of the
 * frame that sends an event (onAnimationEvent, entities.effect); a door that opens with a puff of smoke and closes by
 * itself (self:after, a wait by the name of a method); a turret that creates a shot at each wait (self:spawn), tells
 * it who made it before its init, the shot ending in a spark. Only the three scripts are in the batch: the script of
 * the shot and the sets of animations are loaded because the scripts name them. The state of the lever is kept by the
 * scene and shown without its animation at the next visit (self.animation:show).
 */
public class LuaAnimations2D extends Scene {
    // A frame of 16 pixels is one unit, drawn three times bigger
    private static final float PIXELS_PER_UNIT = 48f;

    // The lever as it was left, for the next visit of the scene (a game keeps it in the state of its map)
    private static boolean leverOn;

    private EntityWorld world;
    private Entity lever;
    private Entity door;
    private Entity turret;
    private Text help;
    private Text status;
    private String statusShown = "";

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"luaanim"};
    }

    @Override
    public void launch(String[] args) {
        DemoCamera.free(this);
        setClearColor(24, 26, 36, 1f);
        camera2D().setPixelsPerUnit(PIXELS_PER_UNIT);
        camera2D().setPos(-3f, -3f);

        world = new EntityWorld("luaanim");
        // A script and nothing else: each one declares its animation
        lever = scripted("lever", 4, 6, "demo/animlever", MapProperties.builder().bool("on", leverOn).build());
        door = scripted("door", 8, 6, "demo/animdoor", MapProperties.EMPTY);
        turret = scripted("turret", 3, 2, "demo/animturret", MapProperties.EMPTY);

        Color4f white = new Color4f(1f, 1f, 1f, 1f);
        help = new Text();
        help.setReferenceCamera(screenCamera2D());
        help.setFontSize(20).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setColor(white)
                .setPosition(new Vector2f(20, 20))
                .setText("Entities written only in Lua (scripts/demo/anim*.lua): animation declared by the script, "
                        + "events of the frames,\neffects (entities.effect), a door that closes by itself "
                        + "(self:after), shots created by the turret (self:spawn)\nK: the lever (turned on, it "
                        + "opens the door; left on, it is shown on without its animation at the next visit)\n"
                        + "ZQSD / arrows, right drag, wheel: camera   ESC: menu   Commands: entities list, anim sets, "
                        + "lua api, resources");
        status = new Text();
        status.setReferenceCamera(screenCamera2D());
        status.setFontSize(18).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setColor(white)
                .setPosition(new Vector2f(20, 130));
    }

    private Entity scripted(String name, float x, float y, String script, MapProperties properties) {
        Entity entity = new Entity(name).setBox(x, y, 1, 1);
        entity.add(new ScriptComponent(script, properties));
        world.add(entity);
        return entity;
    }

    @Override
    public void update() {
        super.update();
        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            sceneManager().setNewScene(new MenuScene(), new String[]{});
            return;
        }
        if (context().getInputManager().inputPressed(ActionId.INTERACT))
            interact();

        world.update(GameTime.DeltaTime());
        leverOn = truth(lever, "isOn");

        String text = describe();
        if (!text.equals(statusShown)) {
            statusShown = text;
            status.setText(text);
        }
    }

    // The callback onInteract of the lever (declared by the demo), the lever itself given as who
    private void interact() {
        ScriptComponent script = lever.component(ScriptComponent.class);
        IScriptRef who = script.tableOf(lever);
        if (who == null)
            return;
        try {
            IScriptCall call = script.call("onInteract");
            if (call != null)
                call.arg(who).invoke();
        } finally {
            who.release();
        }
    }

    // What a function of the script of an entity answers, false when its script does not run
    private static boolean truth(Entity entity, String function) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        IScriptFunction defined = script.function(function);
        if (defined == null)
            return false;
        IScriptCall call = defined.call().arg(script.self());
        return call.invoke(1) && call.bool(0);
    }

    private static String clip(Entity entity) {
        AnimationComponent animation = entity.component(AnimationComponent.class);
        return animation == null ? "no animation" : animation.animator().getCurrentName();
    }

    private String describe() {
        StringBuilder text = new StringBuilder();
        text.append("Lever: ").append(clip(lever)).append("   Door: ").append(clip(door));
        int shots = 0;
        int effects = 0;
        List<Entity> entities = world.entities();
        for (int index = 0; index < entities.size(); ++index) {
            Entity entity = entities.get(index);
            if (entity == lever || entity == door || entity == turret)
                continue;
            if (entity.component(ScriptComponent.class) != null)
                ++shots;
            else
                ++effects;
        }
        text.append("\nShots in flight: ").append(shots).append("   Effects: ").append(effects);
        for (Entity entity : new Entity[]{lever, door, turret}) {
            ScriptComponent script = entity.component(ScriptComponent.class);
            if (script.isDisabled())
                text.append('\n').append(entity.name()).append(" disabled: ").append(script.failure());
        }
        return text.toString();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        world.draw();
        help.display();
        status.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        if (world != null) {
            // The animations unload their renderers as their entities leave
            world.clear();
            world.unregister();
        }
        if (help != null)
            help.unload();
        if (status != null)
            status.unload();
    }
}
