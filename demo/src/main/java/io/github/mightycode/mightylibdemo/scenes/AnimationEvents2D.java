package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.Animation;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.AnimationStateMachine;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import org.joml.Vector2f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.lwjgl.glfw.GLFW.*;

/**
 * The animations read from an export of Aseprite (knight.aseprite.json): clips from the tags, origin, point "hand"
 * and boxes "hurt" and "hit" from the slices, events from the layer "events". An entity plays them through an
 * AnimationComponent driven by an AnimationStateMachine: idle, walk while an arrow is held (turned by the flip),
 * attack on Space back to idle when its clip ends. The events reach the entity (hook) and are listed; G switches the
 * drawing of the points and boxes (command anim draw), T a tint. The arrows move the knight: no free camera.
 */
public class AnimationEvents2D extends Scene {
    private static final float SCALE = 8;
    private static final float SPEED = 240;
    private static final int EVENTS_SHOWN = 10;

    private EntityWorld world;
    private Knight knight;
    private AnimationStateMachine machine;
    private Text help;
    private Text status;
    private boolean moving;
    private boolean attack;
    private boolean poisoned;
    private static final Color4f WHITE = new Color4f(1f, 1f, 1f, 1f);
    private static final Color4f POISONED = new Color4f(0.55f, 1f, 0.45f, 1f);

    // Lists the events of its animation
    private static final class Knight extends Entity {
        private final Deque<String> events = new ArrayDeque<>();
        private int count;

        @Override
        protected void onAnimationEvent(String event, int frame, AnimationComponent component) {
            events.addFirst(++count + "  " + component.animator().getCurrentName() + " frame " + frame + ": " + event);
            if (events.size() > EVENTS_SHOWN)
                events.removeLast();
        }

        @Override
        protected void onAnimationEnd(AnimationComponent component) {
            events.addFirst(++count + "  " + component.animator().getCurrentName() + ": end");
            if (events.size() > EVENTS_SHOWN)
                events.removeLast();
        }
    }

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"animevents"};
    }

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .keys("Left and Right walk: the arrows move the knight, no free camera",
                        "Space attacks",
                        "G switches the drawing of the points (crosses) and boxes",
                        "T switches a tint (drawn in the batch)")
                .commands("anim sets",
                        "anim entity knight",
                        "anim draw on|off");

        setClearColor(40, 44, 56, 1f);

        Animator animator = new Animator(resources().getResource(AnimationSetData.class, "knight"));
        Animation2DRenderer renderer = new Animation2DRenderer(EngineResources.TEXTURE_2D);
        renderer.setMainTextureChannel("knight");
        renderer.init(animator);
        renderer.setScale(new Vector2f(SCALE));

        machine = new AnimationStateMachine(animator);
        machine.state("idle").to("walk", () -> moving);
        machine.state("walk").to("idle", () -> !moving);
        machine.state("attack").toWhenFinished("idle");
        machine.any("attack", () -> attack, 1);
        machine.start("idle");

        world = new EntityWorld();
        world.setAnimationDebugDrawEnabled(true);
        knight = new Knight();
        knight.setName("knight").setPosition(640, 560);
        knight.add(new AnimationComponent(renderer).setStateMachine(machine));
        world.add(knight);

        Color4f white = new Color4f(1f, 1f, 1f, 1f);
        help = new Text();
        help.setFontSize(22).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(20, 20)).setColor(white)
                .setText("Left / Right: walk   Space: attack   G: points and boxes   T: tint   ESC: menu\n"
                        + "Commands: anim sets, anim entity knight, anim draw on|off");
        status = new Text();
        status.setFontSize(20).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(20, 100)).setColor(new Color4f(0.8f, 0.9f, 1f, 1f));
    }

    @Override
    public void update() {
        super.update();

        IInputManager inputs = context().getInputManager();
        KeyboardManager keyboard = context().getKeyboardManager();
        if (inputs.inputPressed(ActionId.ESCAPE)) {
            sceneManager().setNewScene(new MenuScene(), new String[]{});
            return;
        }
        if (keyboard.keyPressed(GLFW_KEY_G))
            world.setAnimationDebugDrawEnabled(!world.isAnimationDebugDrawEnabled());
        if (keyboard.keyPressed(GLFW_KEY_T)) {
            poisoned = !poisoned;
            knight.component(AnimationComponent.class).renderer().setTint(poisoned ? POISONED : WHITE);
        }

        boolean left = inputs.getState(ActionId.MOVE_LEFT_2D);
        boolean right = inputs.getState(ActionId.MOVE_RIGHT_2D);
        int direction = (right ? 1 : 0) - (left ? 1 : 0);
        attack = keyboard.keyPressed(GLFW_KEY_SPACE);
        moving = direction != 0;
        AnimationComponent animation = knight.component(AnimationComponent.class);
        if (direction != 0 && !"attack".equals(machine.current())) {
            animation.setFlipX(direction < 0);
            float x = Math.max(100, Math.min(1180, knight.x() + direction * SPEED * GameTime.DeltaTime()));
            knight.setPosition(x, knight.y());
        }

        world.update();
        world.debugDraw(debugDraw());

        Animation played = animation.animator().getCurrentAnimation();
        StringBuilder text = new StringBuilder().append("state ").append(machine.current()).append(", clip ")
                .append(played.clipName()).append(", frame ").append(played.getCurrentFrame() + 1).append("/")
                .append(played.clipPlayed().frameCount()).append("\nEvents:");
        for (String event : knight.events)
            text.append("\n").append(event);
        status.setText(text.toString());
    }

    // Read by the tests
    String state() {
        return machine.current();
    }

    List<String> events() {
        return new ArrayList<>(knight.events);
    }

    float knightX() {
        return knight.x();
    }

    boolean isTurnedLeft() {
        return knight.component(AnimationComponent.class).isFlipX();
    }

    @Override
    public void display() {
        clear();
        world.draw();
        help.display();
        status.display();
        super.display();
        demoHelp.display();
    }

    @Override
    public void unload() {
        super.unload();
        if (world != null)
            world.clear();
        if (help != null)
            help.unload();
        if (status != null)
            status.unload();
    }
}
