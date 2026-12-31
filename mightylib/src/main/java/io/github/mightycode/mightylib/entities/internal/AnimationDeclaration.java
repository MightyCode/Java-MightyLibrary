package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.IDeclaredState;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.resources.map.TileSetAnimations;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.utils.Logger;

/**
 * The animation a script declares for its entities ({@code components = { animation = { set = "lever" } }}): its
 * fields read and checked ({@link #Read(DeclaredFields)}), then a renderer of the set and an
 * {@link AnimationComponent} made on the main thread ({@link #Make}, the reader of the declarable).
 */
public final class AnimationDeclaration {
    /** The fields of the declarable {@code animation}. */
    public static final ScriptFields FIELDS = ScriptFields.of("An animation of a set of the resources, drawn at the "
                    + "entity: self.animation, its events to onAnimationEvent")
            .field("set", EScriptFieldType.STRING, "The name of the set of animations; without it, an entity of a "
                    + "tile object is drawn by its tile (the set of its tile set, exported as .tsj)")
            .field("clip", EScriptFieldType.STRING, "The clip played at first: the first of the set by default, the "
                    + "clip of its tile without set")
            .field("offset", EScriptFieldType.NUMBERS, "{x, y}: drawn at the top left corner of the entity plus "
                    + "this offset, units; {0, 0} by default")
            .field("flipX", EScriptFieldType.BOOLEAN, "Mirrored left to right; without set, as its tile object is")
            .field("flipY", EScriptFieldType.BOOLEAN, "Mirrored top to bottom; without set, as its tile object is")
            .field("speed", EScriptFieldType.NUMBER, "Multiplies the time of every clip, negative: backwards; 1 by default")
            .field("signalEvents", EScriptFieldType.BOOLEAN, "Each event is also a signal to the entity itself");

    public final String set;
    // Null: the first clip of the set
    public final String clip;
    public final float offsetX;
    public final float offsetY;
    public final boolean flipX;
    public final boolean flipY;
    public final float speed;
    public final boolean signalEvents;

    private AnimationDeclaration(String set, String clip, float offsetX, float offsetY, boolean flipX, boolean flipY,
                                 float speed, boolean signalEvents) {
        this.set = set;
        this.clip = clip;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.flipX = flipX;
        this.flipY = flipY;
        this.speed = speed;
        this.signalEvents = signalEvents;
    }

    /**
     * The declaration of these fields, the set required.
     * @throws ScriptException for a value refused: at the line of the components of the script
     */
    public static AnimationDeclaration Read(DeclaredFields fields) {
        return Read(fields, null);
    }

    /**
     * The declaration of these fields for an entity: without set, an entity made from a tile object is drawn by its
     * tile (the set of animations of its tile set, the clip of its tile by default, mirrored as the object is).
     * @param entity null: the set required
     * @throws ScriptException for a value refused: at the line of the components of the script
     */
    public static AnimationDeclaration Read(DeclaredFields fields, Entity entity) {
        String set = fields.string("set", null);
        String clip = fields.string("clip", null);
        if (clip != null && clip.isEmpty())
            throw new ScriptException("clip: an empty name");
        boolean flipX = fields.bool("flipX", false);
        boolean flipY = fields.bool("flipY", false);
        if (set == null) {
            MapObject object = entity == null ? null : entity.mapObject();
            if (object == null || object.tileSet() == null)
                throw new ScriptException("set: the name of a set of animations is required (only an entity of a "
                        + "tile object is drawn by its tile without it)");
            TileSet tileSet = object.tileSet();
            set = tileSet.getDataName();
            if (set.indexOf('#') >= 0)
                throw new ScriptException("set: the tile set of the object is written in its map (" + set + "): "
                        + "export the tile set (.tsj) to draw the entity by its tile");
            if (clip == null)
                clip = TileSetAnimations.clipName(tileSet, object.tileId());
            int orientation = object.tileOrientation();
            int flip = (orientation / 4) % 4;
            if (!fields.has("flipX"))
                flipX = (flip & 1) != 0;
            if (!fields.has("flipY"))
                flipY = (flip & 2) != 0;
            if (object.rotation() != 0 || orientation % 4 != 0)
                Logger.Warn(Logger.CATEGORY_ENTITIES, entity + ": its tile object is rotated, drawn without");
        } else if (set.isEmpty()) {
            throw new ScriptException("set: the name of a set of animations is required");
        }
        double[] offset = fields.numbers("offset");
        if (offset != null && offset.length != 2)
            throw new ScriptException("offset: 2 numbers {x, y}, got " + offset.length);
        double speed = fields.number("speed", 1);
        if (Double.isNaN(speed) || Double.isInfinite(speed))
            throw new ScriptException("speed: a finite number, got " + speed);
        return new AnimationDeclaration(set, clip, offset == null ? 0 : (float) offset[0],
                offset == null ? 0 : (float) offset[1], flipX, flipY, (float) speed, fields.bool("signalEvents", false));
    }

    /**
     * The reader of the declarable: the component of an animator of the set (the resources the scripts of the world of
     * the entity are read in), drawn with a window (AnimationComponent.of). Main thread.
     * @throws ScriptException for a value refused, a set or a clip unknown
     */
    public static EntityComponent Make(Entity entity, DeclaredFields fields) {
        AnimationDeclaration declaration = Read(fields, entity);
        Animator animator = DeclaredAnimator(entity, declaration.set, declaration.clip, declaration.speed);
        AnimationComponent component;
        try {
            component = AnimationComponent.of(animator);
        } catch (IllegalStateException e) {
            // No view to draw it through: a mistake of the script or of its caller, said as such
            throw new ScriptException(e.getMessage());
        }
        return component.setFlipX(declaration.flipX).setFlipY(declaration.flipY)
                .setOffset(declaration.offsetX, declaration.offsetY).setSignalEvents(declaration.signalEvents);
    }

    /** What the script did with the animation, except the values its new version declares anew. */
    static IDeclaredState Keep(AnimationComponent previous, DeclaredFields before) {
        ClipState clip = new ClipState(previous.animator());
        return (component, fields) -> {
            AnimationComponent next = (AnimationComponent) component;
            clip.restore(next.animator(), before, fields);
            next.setVisible(previous.isVisible());
            if (fields.isSame(before, "flipX"))
                next.setFlipX(previous.isFlipX());
            if (fields.isSame(before, "flipY"))
                next.setFlipY(previous.isFlipY());
        };
    }

    /**
     * The animator of a declared set (the resources the scripts of the world of the entity are read in), playing the
     * clip (null: the first of the set) at the speed; shared by the declarables animation and light. Main thread.
     * @throws ScriptException for a set or a clip unknown
     */
    static Animator DeclaredAnimator(Entity entity, String set, String clip, float speed) {
        Resources resources = EntitiesAccess.scriptSpawns().resourcesOf(entity);
        if (resources == null || !resources.isExistingResource(AnimationSetData.class, set))
            throw new ScriptException("set: no set of animations '" + set + "'");
        Animator animator = new Animator(resources, resources.getResource(AnimationSetData.class, set));
        if (clip != null && !animator.has(clip))
            throw new ScriptException("clip: no clip '" + clip + "' in the set " + set);
        if (clip != null)
            animator.play(clip);
        if (speed != 1)
            animator.setAllAnimationSpeed(speed);
        return animator;
    }
}
