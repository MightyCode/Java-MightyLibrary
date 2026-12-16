package io.github.mightycode.mightylibdemo.scenes.sprites;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.Animation;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.AnimationStateMachine;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;

/**
 * The animations read from an export of Aseprite (knight.aseprite.json): clips from the tags, origin, point "hand" and
 * boxes "hurt" and "hit" from the slices, events from the layer "events". A knight entity plays them through an
 * AnimationComponent driven by an AnimationStateMachine: idle, walk along its round (KnightPatrol, turned by the flip),
 * attack on ATTACK back to idle when its clip ends. Its events reach the entity (hook) and are listed; DEBUG_DRAW
 * switches the drawing of the points and boxes (command anim draw).
 */
public final class AsepriteZone {
    /** Makes the knight attack. */
    public static final int ATTACK = GLFW_KEY_SPACE;
    /** Switches the drawing of the points (crosses) and boxes of the frames. */
    public static final int DEBUG_DRAW = GLFW_KEY_G;

    private static final float SCALE = 8;
    // Half of the frame of 16 pixels of the knight, scaled: its origin is the middle of its bottom
    private static final float HALF_WIDTH = 8 * SCALE;
    private static final float SPEED = 160;
    private static final float PAUSE = 1;
    private static final int EVENTS_SHOWN = 10;

    private final DemoZoneArea area;

    private EntityWorld world;
    private Knight knight;
    private AnimationStateMachine machine;
    private KnightPatrol patrol;
    private Text status;
    private String shownStatus = "";
    private boolean attack;

    // Lists the events of its animation, newest first
    private static final class Knight extends Entity {
        private final Deque<String> events = new ArrayDeque<>();
        private int count;

        @Override
        protected void onAnimationEvent(String event, int frame, AnimationComponent component) {
            add(component.animator().getCurrentName() + " frame " + frame + ": " + event);
        }

        @Override
        protected void onAnimationEnd(AnimationComponent component) {
            add(component.animator().getCurrentName() + ": end");
        }

        private void add(String event) {
            events.addFirst(++count + "  " + event);
            if (events.size() > EVENTS_SHOWN)
                events.removeLast();
        }
    }

    // rect = {left, top, width, height} in units of the world
    public AsepriteZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    /** knightSet = the animation set read from knight.aseprite.json, its texture channel "knight" loaded. */
    public void launch(AnimationSetData knightSet) {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Aseprite animations");
        area.text(DemoZoneArea.MARGIN, 52, 18).setText("knight.aseprite.json: clips from the tags, origin, point "
                + "and boxes from the slices, events of the frames; a state machine plays them");
        status = area.text(DemoZoneArea.MARGIN, 110, 20);

        Animator animator = new Animator(knightSet);
        Animation2DRenderer renderer = new Animation2DRenderer(EngineResources.TEXTURE_2D);
        renderer.setMainTextureChannel("knight");
        renderer.init(animator);
        renderer.setScale(new Vector2f(SCALE));

        machine = new AnimationStateMachine(animator);
        machine.state("idle").to("walk", () -> patrol.direction() != 0);
        machine.state("walk").to("idle", () -> patrol.direction() == 0);
        machine.state("attack").toWhenFinished("idle");
        machine.any("attack", () -> attack, 1);
        machine.start("idle");

        float left = area.x() + DemoZoneArea.MARGIN + HALF_WIDTH;
        float right = area.x() + area.width() - DemoZoneArea.MARGIN - HALF_WIDTH;
        patrol = new KnightPatrol(left, right, SPEED, PAUSE);

        world = new EntityWorld("aseprite");
        world.setAnimationDebugDrawEnabled(true);
        knight = new Knight();
        knight.setName("knight").setPosition(patrol.x(), area.y() + area.height() - 40);
        knight.add(new AnimationComponent(renderer).setStateMachine(machine)
                .setFlipX(patrol.isTurnedLeft()));
        world.add(knight);
    }

    // draw = the debug drawings of the scene, in units of the world
    public void update(KeyboardManager keyboard, DebugDraw2D draw) {
        if (keyboard.keyPressed(DEBUG_DRAW))
            world.setAnimationDebugDrawEnabled(!world.isAnimationDebugDrawEnabled());
        attack = keyboard.keyPressed(ATTACK);

        // The machine enters attack in world.update() below: the key stops the round from this frame
        patrol.update(GameTime.DeltaTime(), attack || "attack".equals(machine.current()));
        AnimationComponent animation = knight.component(AnimationComponent.class);
        animation.setFlipX(patrol.isTurnedLeft());
        knight.setPosition(patrol.x(), knight.y());

        world.update();
        world.debugDraw(draw);

        Animation played = animation.animator().getCurrentAnimation();
        StringBuilder text = new StringBuilder().append("state ").append(machine.current()).append(", clip ")
                .append(played.clipName()).append(", frame ").append(played.getCurrentFrame() + 1).append("/")
                .append(played.clipPlayed().frameCount()).append("\nEvents:");
        for (String event : knight.events)
            text.append("\n").append(event);
        String shown = text.toString();
        if (!shown.equals(shownStatus)) {
            shownStatus = shown;
            status.setText(shown);
        }
    }

    public void display() {
        area.display();
        world.draw();
    }

    // Also for a zone not launched yet: the launch of an earlier zone failed
    public void unload() {
        area.unload();
        if (world != null) {
            world.clear();
            world.unregister();
            world = null;
        }
    }

    // Read by the tests
    public String state() {
        return machine.current();
    }

    public List<String> events() {
        return new ArrayList<>(knight.events);
    }

    public float knightX() {
        return knight.x();
    }

    public boolean isTurnedLeft() {
        return knight.component(AnimationComponent.class).isFlipX();
    }

    public boolean isDebugDrawEnabled() {
        return world.isAnimationDebugDrawEnabled();
    }
}
