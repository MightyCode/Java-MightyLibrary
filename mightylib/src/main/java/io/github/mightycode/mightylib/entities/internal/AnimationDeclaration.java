package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;

/**
 * The animation a script declares for its entities ({@code components = { animation = { set = "lever" } }}): its
 * fields read and checked ({@link #Read(DeclaredFields)}), then a renderer of the set and an
 * {@link AnimationComponent} made on the main thread ({@link #Make}, the reader of the declarable).
 */
public final class AnimationDeclaration {
    /** The fields of the declarable {@code animation}. */
    public static final ScriptFields FIELDS = ScriptFields.of("An animation of a set of the resources, drawn at the "
                    + "entity: self.animation, its events to onAnimationEvent")
            .field("set", EScriptFieldType.STRING, "The name of the set of animations (required)")
            .field("clip", EScriptFieldType.STRING, "The clip played at first: the first of the set by default")
            .field("offset", EScriptFieldType.NUMBERS, "{x, y}: drawn at the top left corner of the entity plus "
                    + "this offset, units; {0, 0} by default")
            .field("flipX", EScriptFieldType.BOOLEAN, "Mirrored left to right")
            .field("speed", EScriptFieldType.NUMBER, "Multiplies the time of every clip, negative: backwards; 1 by default")
            .field("signalEvents", EScriptFieldType.BOOLEAN, "Each event is also a signal to the entity itself");

    public final String set;
    // Null: the first clip of the set
    public final String clip;
    public final float offsetX;
    public final float offsetY;
    public final boolean flipX;
    public final float speed;
    public final boolean signalEvents;

    private AnimationDeclaration(String set, String clip, float offsetX, float offsetY, boolean flipX, float speed,
                                 boolean signalEvents) {
        this.set = set;
        this.clip = clip;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.flipX = flipX;
        this.speed = speed;
        this.signalEvents = signalEvents;
    }

    /**
     * The declaration of these fields.
     * @throws ScriptException for a value refused: at the line of the components of the script
     */
    public static AnimationDeclaration Read(DeclaredFields fields) {
        String set = fields.string("set", null);
        if (set == null || set.isEmpty())
            throw new ScriptException("set: the name of a set of animations is required");
        String clip = fields.string("clip", null);
        if (clip != null && clip.isEmpty())
            throw new ScriptException("clip: an empty name");
        double[] offset = fields.numbers("offset");
        if (offset != null && offset.length != 2)
            throw new ScriptException("offset: 2 numbers {x, y}, got " + offset.length);
        double speed = fields.number("speed", 1);
        if (Double.isNaN(speed) || Double.isInfinite(speed))
            throw new ScriptException("speed: a finite number, got " + speed);
        return new AnimationDeclaration(set, clip, offset == null ? 0 : (float) offset[0],
                offset == null ? 0 : (float) offset[1], fields.bool("flipX", false), (float) speed,
                fields.bool("signalEvents", false));
    }

    /**
     * The reader of the declarable: the component of an animator of the set (the resources the scripts of the world of
     * the entity are read in), drawn with a window (AnimationComponents.Make). Main thread.
     * @throws ScriptException for a value refused, a set or a clip unknown
     */
    public static EntityComponent Make(Entity entity, DeclaredFields fields) {
        AnimationDeclaration declaration = Read(fields);
        Resources resources = EntitiesAccess.scriptSpawns().resourcesOf(entity);
        if (resources == null || !resources.isExistingResource(AnimationSetData.class, declaration.set))
            throw new ScriptException("set: no set of animations '" + declaration.set + "'");
        AnimationSetData data = resources.getResource(AnimationSetData.class, declaration.set);
        Animator animator = new Animator(resources, data);
        if (declaration.clip != null && !animator.has(declaration.clip))
            throw new ScriptException("clip: no clip '" + declaration.clip + "' in the set " + declaration.set);

        AnimationComponent component = AnimationComponents.Make(animator);
        if (declaration.clip != null)
            animator.play(declaration.clip);
        if (declaration.speed != 1)
            animator.setAllAnimationSpeed(declaration.speed);
        return component.setFlipX(declaration.flipX).setOffset(declaration.offsetX, declaration.offsetY)
                .setSignalEvents(declaration.signalEvents);
    }
}
