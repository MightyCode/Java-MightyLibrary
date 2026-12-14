package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.scenes.luaapi.CounterComponent;
import io.github.mightycode.mightylibdemo.scenes.luaapi.LuaApiActor;
import io.github.mightycode.mightylibdemo.scenes.luaapi.LuaApiScripting;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * The API of the scripts in a room built by the code (scripts/demo/api*.lua): the actor runs on the actions of the
 * demo read by its script (input.held, self.body:setVelocity, self.sprite:setFlipX, self:speed() a method of the
 * demo on LuaApiActor); K interacts with the lever near it (onInteract, a callback declared by the demo, called with
 * the actor as who), which plays a sound (sound.play), writes a line of the log (log.info) and toggles the door found
 * by its name (entities.find): the door open leaves the physics (self.body:setSolid), fades (self.sprite:setColor)
 * and shakes the camera (camera.shake). The zone on the right counts the entities in it (entities.findIn) into a
 * component of the demo seen as self.counter. Declared entirely in Lua (components.body, no body made in Java): an
 * enemy of the category enemy that patrols by self.body:move and turns back when blocked (the actor sees the enemies,
 * the enemy walks through the actor), a crate pushed by the actor and the enemy, a ghost whose mask sees nothing (through the door
 * closed).
 */
public class LuaApi2D extends Scene {
    // The room, in units (tiles of 16 pixels)
    private static final float PIXELS_PER_UNIT = 16f;
    private static final float WIDTH = 30f;
    private static final float HEIGHT = 12f;
    private static final float FLOOR = 10f;
    private static final float GRAVITY = 30f;
    // How far from the actor the lever answers K, units
    private static final float REACH = 1.5f;

    private ArcadeWorld2D physics;
    private EntityWorld world;
    private LuaApiActor actor;
    private CounterComponent zoneCounter;
    private final List<Entity> near = new ArrayList<>();
    private Text help;
    private Text status;
    private String statusShown = "";

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"luaapi"};
    }

    @Override
    public void launch(String[] args) {
        DemoCamera.free(this);
        setClearColor(24, 26, 36, 1f);
        camera2D().setPixelsPerUnit(PIXELS_PER_UNIT);
        camera2D().setPos(-1f, -1f);

        physics = new ArcadeWorld2D("luaapi").setPixelsPerUnit(PIXELS_PER_UNIT).setGravity(0, GRAVITY);
        world = new EntityWorld("luaapi");
        // The bodies the scripts declare go to this physics world
        world.setPhysics(physics);

        // The floor and the walls: bodies without script
        solid("floor", 0, FLOOR, WIDTH, HEIGHT - FLOOR, new Color4f(0.3f, 0.32f, 0.4f, 1f));
        solid("left wall", -1, 0, 1, HEIGHT, new Color4f(0.3f, 0.32f, 0.4f, 1f));
        solid("right wall", WIDTH, 0, 1, HEIGHT, new Color4f(0.3f, 0.32f, 0.4f, 1f));

        actor = new LuaApiActor();
        actor.setBox(3, FLOOR - 2, 1, 2);
        actor.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        actor.add(sprite(1, 2, new Color4f(0.3f, 0.8f, 0.45f, 1f)));
        actor.add(new ScriptComponent("demo/apiactor"));
        world.add(actor);
        // The actor is stopped by the solids and by the enemies
        ArcadeBody actorBody = actor.component(ArcadeBodyComponent.class).body();
        actorBody.setMask(physics.collisionCategories().mask(CollisionCategories.SOLID, LuaApiScripting.ENEMY));

        Entity lever = new Entity("lever").setBox(8, FLOOR - 1, 0.5f, 1);
        lever.add(sprite(0.5f, 1, new Color4f(0.45f, 0.5f, 0.65f, 1f)));
        lever.add(new ScriptComponent("demo/apilever"));
        world.add(lever);

        Entity door = new Entity("door").setBox(14, FLOOR - 4, 1, 4);
        door.add(new ArcadeBodyComponent(physics, EArcadeRole.KINEMATIC));
        door.add(sprite(1, 4, new Color4f(0.6f, 0.38f, 0.2f, 1f)));
        door.add(new ScriptComponent("demo/apidoor"));
        world.add(door);

        // Their bodies declared by their scripts: a sprite and a script only
        scripted("enemy", 6, FLOOR - 1, 1, 1, new Color4f(0.85f, 0.25f, 0.3f, 1f), "demo/apienemy");
        scripted("crate", 11, FLOOR - 1, 1, 1, new Color4f(0.75f, 0.6f, 0.3f, 1f), "demo/apicrate");
        scripted("ghost", 6, FLOOR - 4, 0.75f, 0.75f, new Color4f(0.85f, 0.85f, 1f, 0.6f), "demo/apighost");

        Entity zone = new Entity("zone").setBox(18, FLOOR - 5, 10, 5);
        zone.add(sprite(10, 5, new Color4f(0.35f, 0.55f, 0.9f, 0.15f)));
        zoneCounter = zone.add(new CounterComponent());
        zone.add(new ScriptComponent("demo/apizone"));
        world.add(zone);

        Color4f white = new Color4f(1f, 1f, 1f, 1f);
        help = new Text();
        help.setReferenceCamera(screenCamera2D());
        help.setFontSize(20).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setColor(white)
                .setPosition(new Vector2f(20, 20))
                .setText("The API of the scripts (scripts/demo/api*.lua): sub-objects body and sprite, modules input, "
                        + "sound, log, entities, camera,\nthe callback onInteract, the component counter and the "
                        + "method speed of the demo; declared in Lua (components.body):\nthe red enemy (patrols, "
                        + "blocks the actor, pushes the crate), the crate, the ghost (sees nothing: through the door)\n"
                        + "J L: run   I: jump   K: the lever (opens the door)   ZQSD / arrows, right drag, wheel: "
                        + "camera   ESC: menu\nCommands: lua api, lua api --luals, entities list, lua info, physics "
                        + "bodies");
        status = new Text();
        status.setReferenceCamera(screenCamera2D());
        status.setFontSize(18).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setColor(white)
                .setPosition(new Vector2f(20, 150));
    }

    // A rectangle of the size of its entity, units; its color changed in place by the scripts
    private SpriteComponent sprite(float width, float height, Color4f color) {
        RectangleRenderer renderer = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        renderer.setReferenceDirection(EDirection.LeftUp);
        renderer.setColorMode(color);
        renderer.setSizePix(width * PIXELS_PER_UNIT, height * PIXELS_PER_UNIT);
        return new SpriteComponent(renderer);
    }

    private void scripted(String name, float x, float y, float width, float height, Color4f color,
                          String script) {
        Entity entity = new Entity(name).setBox(x, y, width, height);
        entity.add(sprite(width, height, color));
        entity.add(new ScriptComponent(script));
        world.add(entity);
    }

    private void solid(String name, float x, float y, float width, float height, Color4f color) {
        Entity solid = new Entity(name).setBox(x, y, width, height);
        solid.add(new ArcadeBodyComponent(physics, EArcadeRole.KINEMATIC));
        solid.add(sprite(width, height, color));
        world.add(solid);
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

        physics.step(GameTime.DeltaTime());
        world.update(GameTime.DeltaTime());

        String text = describe();
        if (!text.equals(statusShown)) {
            statusShown = text;
            status.setText(text);
        }
    }

    // The callback onInteract of the entities near the actor, the actor given as who
    private void interact() {
        world.findIn(actor.x() - REACH, actor.y(), actor.width() + 2 * REACH, actor.height(), near);
        for (int index = 0; index < near.size(); ++index) {
            ScriptComponent script = near.get(index).component(ScriptComponent.class);
            if (script == null || near.get(index) == actor)
                continue;
            // The table of the actor first: any use of the scripts ends a call being built
            IScriptRef who = script.tableOf(actor);
            if (who == null)
                continue;
            try {
                IScriptCall call = script.call("onInteract");
                if (call != null)
                    call.arg(who).invoke();
            } finally {
                who.release();
            }
        }
        near.clear();
    }

    private String describe() {
        Entity door = world.find("door");
        ScriptComponent doorScript = door == null ? null : door.component(ScriptComponent.class);
        boolean open = door != null && !door.component(ArcadeBodyComponent.class).isSolid();
        StringBuilder text = new StringBuilder();
        text.append("Door: ").append(open ? "open" : "closed");
        if (doorScript != null && doorScript.isDisabled())
            text.append(" (disabled: ").append(doorScript.failure()).append(')');
        text.append("\nIn the zone: ").append(zoneCounter.value()).append(" entity(ies)");
        ScriptComponent actorScript = actor.component(ScriptComponent.class);
        if (actorScript.isDisabled())
            text.append("\nActor disabled: ").append(actorScript.failure());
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
            // The sprites unload their renderers as their entities leave
            world.clear();
            world.unregister();
        }
        if (physics != null)
            physics.unregister();
        if (help != null)
            help.unload();
        if (status != null)
            status.unload();
    }
}
