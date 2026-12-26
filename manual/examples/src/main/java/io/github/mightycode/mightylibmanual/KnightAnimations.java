package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.FlashComponent;
import io.github.mightycode.mightylib.entities.ShakeComponent;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.animation.Animation;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.AnimationStateMachine;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.animation.IAnimationListener;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/**
 * The example of the page about animations: the knight exported from Aseprite (assets/knight/animations), its clips
 * chosen by a state machine, the events of its frames heard by a listener or by an entity, the box of its sword, the
 * flash and the shake of what it hurts.
 */
public final class KnightAnimations {
    /** The settings of the game: its files in its jar. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new KnightPlugin());
    }

    // The files of the game in its jar (src/main/resources/assets/knight/)
    private static final class KnightPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "knight";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath();
        }
    }

    private final Animator animator;
    private final AnimationStateMachine machine;
    private final List<String> heard = new ArrayList<>();
    private boolean moving;
    private boolean attack;

    /** The animations of the knight, from its set (loaded or not yet: the fallback is played meanwhile). */
    public KnightAnimations(AnimationSetData knight) {
        // @start region=listener
        // The first clip of the set plays at first; play changes it by its name
        animator = new Animator(knight);
        animator.setListener(new IAnimationListener() {
            @Override
            public void onAnimationEvent(Animation animation, String event, int frame) {
                // "step" plays a sound, "hit" looks for enemies in the box of the sword...
                heard.add(animation.clipName() + " " + event);
            }

            @Override
            public void onAnimationEnd(Animation animation) {
                heard.add(animation.clipName() + " end");
            }
        });
        // @end

        // @start region=machine
        machine = new AnimationStateMachine(animator);
        machine.state("idle").to("walk", () -> moving);
        machine.state("walk").to("idle", () -> !moving);
        // Back to idle when the clip of the attack ends (it plays once)
        machine.state("attack").toWhenFinished("idle");
        // From any state, before their own transitions
        machine.any("attack", () -> attack, 1);
        machine.start("idle");
        // @end
    }

    // @start region=tick
    /** One tick: the state machine chooses the clip, then the animator advances and sends the events it crosses. */
    public void update(boolean moving, boolean attack, float seconds) {
        this.moving = moving;
        this.attack = attack;
        machine.update();
        animator.update(seconds);
    }
    // @end

    /** The state of the machine: idle, walk or attack. */
    public String state() {
        return machine.current();
    }

    /** The events and ends heard, in their order: "walk step", "attack end"... */
    public List<String> heard() {
        return heard;
    }

    // @start region=entity
    // In an entity world: the AnimationComponent updates the state machine, then the animator, and gives the events
    // of the frames to its entity
    static final class Knight extends Entity {
        private final Vector4f sword = new Vector4f();
        private final List<IHurtable> struck = new ArrayList<>();

        @Override
        protected void onAnimationEvent(String event, int frame, AnimationComponent component) {
            // The box "hit" of the frame, in units of the world, where the knight is drawn (flipped or not)
            if ("hit".equals(event) && component.box("hit", sword))
                hurtEnemiesIn(sword.x, sword.y, sword.z, sword.w);
        }

        void hurtEnemiesIn(float x, float y, float width, float height) {
            // The entities of the game that can be hurt in the box, in a list kept (nothing allocated)
            for (IHurtable target : world().findIn(IHurtable.class, x, y, width, height, struck))
                target.hurt();
        }
    }

    // @start region=flash
    // Its FlashComponent flashes its sprites and its animations: white when it is hit, blinks while it is invincible
    static final class Hero extends Entity implements IHurtable {
        private static final Color4f WHITE = new Color4f(1, 1, 1, 1);
        private final FlashComponent flash = add(new FlashComponent());
        // Its ShakeComponent shakes their drawing: the hero itself, its body and its boxes do not move
        private final ShakeComponent shake = add(new ShakeComponent());

        @Override
        public void hurt() {
            flash.play(WHITE, 0.1f);
            // During 0.3 s, from an eighth of a unit down to 0, left and right only
            shake.shake(0.3f, 0.125f, 0);
        }

        // Blinks of 0.2 s during these seconds
        void protect(float seconds) {
            flash.blink(WHITE, 0.2f, seconds);
        }

        boolean isFlashing() {
            return flash.isActive();
        }

        boolean isShaking() {
            return shake.isShaking();
        }
    }
    // @end

    // What the sword hurts: an interface of the game, implemented by its enemies
    interface IHurtable {
        void hurt();
    }
    // @end
}
