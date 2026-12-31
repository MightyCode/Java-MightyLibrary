package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.IDeclaredState;
import io.github.mightycode.mightylib.entities.SoundComponent;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylib.sounds.ESoundPriority;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.sounds.internal.SoundPriorities;

import static io.github.mightycode.mightylib.entities.internal.ScriptChecks.Check;

/**
 * The sound a script declares for its entities ({@code components = { sound = { name = "hum", loop = true } }}): a
 * {@link SoundComponent}; its methods on {@code self.sound}, also those of the sound of an object of a map.
 */
public final class SoundDeclaration {
    /** The fields of the declarable {@code sound}. */
    public static final ScriptFields FIELDS = ScriptFields.of("A sound carried by the entity, heard from it and "
                    + "stopped when it leaves its world (a machine, a voice): self.sound; for a short sound, "
                    + "self:playSound")
            .field("name", EScriptFieldType.STRING, "The name of the sound (required), loaded with the script: an "
                    + "audio file, or a description (.sound) that draws one of several at each launch")
            .field("volume", EScriptFieldType.NUMBER, "0 or more, 1 (as recorded) by default; multiplies the one drawn "
                    + "from its description")
            .field("pitch", EScriptFieldType.NUMBER, "Its speed (more than 0): 2 is one octave higher; 1 by default; "
                    + "multiplies the one drawn from its description")
            .field("loop", EScriptFieldType.BOOLEAN, "It starts again at its end, false by default")
            .field("autoPlay", EScriptFieldType.BOOLEAN, "It starts with the entity, after its init (stopped in "
                    + "it, it is not heard); by default, when it loops")
            .field("range", EScriptFieldType.NUMBER, "The distance from which it is no longer heard, units (more than "
                    + "0); by default the one of its description, else the width of the view")
            .field("fullVolumeRadius", EScriptFieldType.NUMBER, "The distance up to which it keeps its whole volume, "
                    + "units (0 or more); by default the one of its description, else 0")
            .field("size", EScriptFieldType.NUMBERS, "{width, height}: the box it is heard from, centered on its "
                    + "place, units (0 or more); a point by default")
            .field("offset", EScriptFieldType.NUMBERS, "{x, y}: its place at the top left corner of the entity plus "
                    + "this offset, units; the middle of the entity by default")
            .field("node", EScriptFieldType.STRING, "Its node of the gain tree of the project; by default the one of "
                    + "its description, else sfx when it exists, otherwise the root")
            .field("priority", EScriptFieldType.STRING, "Which sound keeps its voice when there are too many: \"low\", "
                    + "\"normal\", \"high\" or \"always\"; by default the one of its description, else \"normal\"")
            .field("fadeOut", EScriptFieldType.NUMBER, "The time it takes to stop, real seconds (0 or more, 0: cut); "
                    + "0.2 by default")
            .field("finishesAlone", EScriptFieldType.BOOLEAN, "Heard to its end when the entity leaves its world, "
                    + "unless its room leaves; false by default");

    private SoundDeclaration() {}

    /**
     * The reader of the declarable: the component, its values checked, its sound known of the resources the scripts of
     * the world of the entity are read in. Main thread.
     *
     * @throws ScriptException for a value refused, a sound or a node unknown: at the line of the components of the
     *                         script
     */
    public static EntityComponent Make(Entity entity, DeclaredFields fields) {
        String name = fields.string("name", null);
        if (name == null || name.isEmpty())
            throw new ScriptException("name: the name of a sound is required");
        Resources resources = EntitiesAccess.scriptSpawns().resourcesOf(entity);
        if (resources == null || !resources.isExistingResource(SoundData.class, name))
            throw new ScriptException("name: no sound '" + name + "'");

        SoundSettings settings = new SoundSettings(name).loop(fields.bool("loop", false));
        Check(() -> settings.volume((float) fields.number("volume", 1)), "volume");
        Check(() -> settings.pitch((float) fields.number("pitch", 1)), "pitch");
        if (fields.has("range"))
            Check(() -> settings.range((float) fields.number("range", 0)), "range");
        if (fields.has("fullVolumeRadius"))
            Check(() -> settings.fullVolumeRadius((float) fields.number("fullVolumeRadius", 0)), "fullVolumeRadius");
        double[] size = Pair(fields, "size", "{width, height}");
        if (size != null)
            Check(() -> settings.size((float) size[0], (float) size[1]), "size");
        SetNode(settings, fields.string("node", null));
        if (fields.has("priority")) {
            ESoundPriority priority = SoundPriorities.Of(fields.string("priority", null));
            if (priority == null)
                throw new ScriptException("priority: " + SoundPriorities.NAMES + ", got \""
                        + fields.string("priority", null) + "\"");
            settings.priority(priority);
        }

        SoundComponent component = new SoundComponent(settings)
                .setAutoPlay(fields.bool("autoPlay", settings.isLooping()))
                .setFinishesAlone(fields.bool("finishesAlone", false));
        Check(() -> component.setFadeOut((float) fields.number("fadeOut", SoundComponent.DEFAULT_FADE_OUT)),
                "fadeOut");
        double[] offset = Pair(fields, "offset", "{x, y}");
        if (offset != null) {
            // Finite once read as floats
            if (!Float.isFinite((float) offset[0]) || !Float.isFinite((float) offset[1]))
                throw new ScriptException("offset: finite numbers, got " + offset[0] + ", " + offset[1]);
            component.setOffset((float) offset[0], (float) offset[1]);
        }
        return component;
    }

    // A sound that played plays the new one, from its position if it is still the same sound (a described one draws
    // another variant, from its start); one that did not stays silent, whatever the new version says of its start
    private static IDeclaredState Keep(SoundComponent previous, DeclaredFields before) {
        // Before the entity is awake, no sound started: the new one starts with it
        boolean awoken = EntitiesAccess.componentStates().isAwoken(previous);
        boolean played = previous.isPlaying();
        boolean variant = previous.sound() != null && previous.sound().variant() != null;
        float seconds = previous.playedSeconds();
        if (awoken)
            previous.stop(0);
        return (component, fields) -> {
            SoundComponent next = (SoundComponent) component;
            if (fields.isSame(before, "volume"))
                next.setVolume(previous.volume());
            if (fields.isSame(before, "pitch"))
                next.setPitch(previous.pitch());
            if (!awoken)
                return;
            if (!played) {
                next.stop(0);
                return;
            }
            next.play();
            if (!variant && fields.isSame(before, "name"))
                next.seek(seconds);
        };
    }

    private static void SetNode(SoundSettings settings, String node) {
        ISoundService service = SoundNodes.Service();
        if (service == null || node == null)
            return;
        if (!SoundNodes.Has(service, node))
            throw new ScriptException("node: unknown gain node " + node + " (a node of the gain tree of the project)");
        settings.node(node);
    }

    private static double[] Pair(DeclaredFields fields, String field, String form) {
        double[] values = fields.numbers(field);
        if (values != null && values.length != 2)
            throw new ScriptException(field + ": 2 numbers " + form + ", got " + values.length);
        return values;
    }

    /** The methods of {@code self.sound}, with the refusals of the declaration. */
    static void Register(ScriptingSection scripting) {
        scripting.component(SoundComponent.class, "sound")
                .function("play", ScriptSignature.of("Plays the sound: from its start when it is over, on when it "
                                + "fades out; nothing when it plays"),
                        (sound, call) -> sound.play())
                .function("restart", ScriptSignature.of("Plays the sound from its start, even when it plays"),
                        (sound, call) -> sound.restart())
                .function("stop", ScriptSignature.of("Stops the sound in this time, real seconds (0: cut), its "
                                + "fadeOut by default; stopped in init, it is not heard at all")
                                .optional("seconds", EScriptType.NUMBER),
                        (sound, call) -> Check(() -> sound.stop((float) call.number(0, sound.fadeOut())),
                                "sound:stop"))
                .function("seek", ScriptSignature.of("Goes to this position in the sound, seconds of its file (0 or "
                                + "more): past its end, a loop goes on, another sound ends; nothing once it is over. "
                                + "In init, the sound starts there").argument("seconds", EScriptType.NUMBER),
                        (sound, call) -> Check(() -> sound.seek((float) call.number(0)), "sound:seek"))
                .function("position", ScriptSignature.of("The position in the sound, seconds of its file")
                                .returns("seconds", EScriptType.NUMBER),
                        (sound, call) -> call.result(sound.playedSeconds()))
                .function("isPlaying", ScriptSignature.of("The sound was launched and is neither over nor stopped")
                                .returns("playing", EScriptType.BOOLEAN),
                        (sound, call) -> call.result(sound.isPlaying()))
                .function("setVolume", ScriptSignature.of("Its volume (0 or more, 1: as recorded), kept for the next "
                                + "times").argument("volume", EScriptType.NUMBER),
                        (sound, call) -> Check(() -> sound.setVolume((float) call.number(0)), "sound:setVolume"))
                .function("volume", ScriptSignature.of("Its volume").returns("volume", EScriptType.NUMBER),
                        (sound, call) -> call.result(sound.volume()))
                .function("setPitch", ScriptSignature.of("Its speed (more than 0, 1: as recorded), kept for the next "
                                + "times").argument("pitch", EScriptType.NUMBER),
                        (sound, call) -> Check(() -> sound.setPitch((float) call.number(0)), "sound:setPitch"))
                .function("pitch", ScriptSignature.of("Its speed").returns("pitch", EScriptType.NUMBER),
                        (sound, call) -> call.result(sound.pitch()));
        scripting.declarable("sound", FIELDS,
                new KeepingReader<>(SoundDeclaration::Make, SoundComponent.class, SoundDeclaration::Keep));
    }
}
