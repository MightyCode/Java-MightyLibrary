package io.github.mightycode.mightylib.entities.combat;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.resources.animation.Animator;
import org.joml.Vector4f;

import java.util.Objects;

// Where the box of a hitbox or of a hurtbox comes from: the box of its entity, a box fixed relative to its top left
// corner (units), or a named box of the current frame of the first AnimationComponent of its entity
final class BoxSource {
    // The frames of an entity: its AnimationComponent; a test gives its own
    interface IFrames {
        // The box of this name of the current frame, in units of the world; false when absent
        boolean box(Entity entity, String name, Vector4f out);

        // The clip played (an identity), null for none
        Object clip(Entity entity);

        // The index of the current frame in its clip
        int frame(Entity entity);

        // The frames are flipped horizontally
        boolean flipX(Entity entity);
    }

    static final IFrames ANIMATION = new IFrames() {
        @Override
        public boolean box(Entity entity, String name, Vector4f out) {
            AnimationComponent animation = entity.component(AnimationComponent.class);
            return animation != null && animation.animator() != null && animation.box(name, out);
        }

        @Override
        public Object clip(Entity entity) {
            Animator animator = animator(entity);
            return animator != null ? animator.getCurrentAnimation() : null;
        }

        @Override
        public int frame(Entity entity) {
            Animator animator = animator(entity);
            return animator != null && animator.getCurrentAnimation() != null
                    ? animator.getCurrentAnimation().getCurrentFrame() : 0;
        }

        @Override
        public boolean flipX(Entity entity) {
            AnimationComponent animation = entity.component(AnimationComponent.class);
            return animation != null && animation.isFlipX();
        }

        private Animator animator(Entity entity) {
            AnimationComponent animation = entity.component(AnimationComponent.class);
            return animation != null ? animation.animator() : null;
        }
    };

    private static final int ENTITY = 0;
    private static final int FIXED = 1;
    private static final int FRAME = 2;

    private int mode = ENTITY;
    private float x;
    private float y;
    private float width;
    private float height;
    private String frameBox;
    private IFrames frames = ANIMATION;
    // The clip and the frame seen at the last resolution: a clip launched again is a new activation
    private Object seenClip;
    private int seenFrame;

    void setEntity() {
        mode = ENTITY;
        frameBox = null;
    }

    void setFixed(float x, float y, float width, float height) {
        if (!(width >= 0) || !(height >= 0) || !Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(width)
                || !Float.isFinite(height))
            throw new IllegalArgumentException("A box of finite numbers and of a size of at least 0 is expected: "
                    + x + ", " + y + ", " + width + ", " + height);
        mode = FIXED;
        frameBox = null;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    void setFrame(String name) {
        Objects.requireNonNull(name, "name");
        if (name.isEmpty())
            throw new IllegalArgumentException("The name of a box of the frames is not empty");
        mode = FRAME;
        frameBox = name;
        seenClip = null;
    }

    // The box of another source, not the clip it saw
    void copyBox(BoxSource other) {
        mode = other.mode;
        x = other.x;
        y = other.y;
        width = other.width;
        height = other.height;
        frameBox = other.frameBox;
        seenClip = null;
    }

    void setFrames(IFrames frames) {
        this.frames = frames;
    }

    String frameBox() {
        return frameBox;
    }

    // The box in units of the world; false without entity, or a frame without that box
    boolean read(Entity entity, Vector4f out) {
        if (entity == null)
            return false;
        switch (mode) {
            case FIXED:
                out.set(entity.x() + x, entity.y() + y, width, height);
                return true;
            case FRAME:
                return frames.box(entity, frameBox, out);
            default:
                out.set(entity.x(), entity.y(), entity.width(), entity.height());
                return true;
        }
    }

    // For a box of the frames: true when another clip plays since the last call, or the same one again (its frame
    // went back); false for the other boxes. Called once per resolution.
    boolean clipLaunched(Entity entity) {
        if (mode != FRAME)
            return false;
        Object clip = frames.clip(entity);
        int frame = frames.frame(entity);
        boolean launched = clip != seenClip || frame < seenFrame;
        seenClip = clip;
        seenFrame = frame;
        return launched;
    }

    // The frames of a box of the frames are flipped horizontally
    boolean flipX(Entity entity) {
        return mode == FRAME && entity != null && frames.flipX(entity);
    }

    String describe() {
        switch (mode) {
            case FIXED:
                return "box " + x + ", " + y + ", " + width + ", " + height;
            case FRAME:
                return "frame box " + frameBox;
            default:
                return "box of the entity";
        }
    }
}
