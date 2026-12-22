package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.internal.SoundNodes;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.EPropertyType;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.sounds.ESoundPriority;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Makes the sound objects of a map, registered by the game under the class name of its choice
 * ({@code registry.entities().register("Sound", new MapSoundFactory())}): an entity at the box of the object carrying
 * a {@link SoundComponent}. A rectangle or an ellipse is a source that has this box as extent (a river: heard whole
 * inside, from its nearest point outside), a point a source at this point. Properties: {@code Sound} (the name of the
 * sound, required, loaded with the map), {@code Volume} (1), {@code Pitch} (1), {@code Loop} (true), {@code AutoPlay}
 * (starts with the map, as {@code Loop}), {@code Range} and {@code FullVolumeRadius} (units, the defaults of
 * {@link SoundSettings}), {@code Node} (of the gain tree: sfx if the project has it, otherwise its root),
 * {@code Priority} (low, normal, high or always). An unknown or invalid property: a WARNING, its default kept.
 */
public final class MapSoundFactory implements IEntityFactory {
    /** The property of the object that names its sound: the sound is loaded with the map, whatever the class. */
    public static final String PROPERTY = "Sound";

    private static final Set<String> KNOWN = Set.of(PROPERTY, "Volume", "Pitch", "Loop", "AutoPlay", "Range",
            "FullVolumeRadius", "Node", "Priority");

    @Override
    public Entity create(MapObject object, EntitySpawnContext context) {
        for (String name : object.properties().names()) {
            if (!KNOWN.contains(name))
                warn(object, "unknown property " + name + ", ignored");
        }

        Entity entity = context.place(new Entity(object.name()));
        String sound = text(object, PROPERTY);
        if (sound == null) {
            warn(object, "no " + PROPERTY + " (a string: the name of a sound), nothing is played");
            return entity;
        }

        SoundSettings settings = new SoundSettings(sound);
        if (object.shape() != EMapObjectShape.POINT) {
            if (object.shape() == EMapObjectShape.POLYGON || object.shape() == EMapObjectShape.POLYLINE)
                warn(object, "a sound has the extent of a box: the one around its points is taken");
            if (object.rotation() != 0)
                warn(object, "the box of a sound is not turned: its rotation is ignored");
            settings.size(Math.max(0, context.width()), Math.max(0, context.height()));
        }
        number(object, "Volume", settings::volume);
        number(object, "Pitch", settings::pitch);
        number(object, "Range", settings::range);
        number(object, "FullVolumeRadius", settings::fullVolumeRadius);
        settings.loop(bool(object, "Loop", true));
        node(object, settings);
        priority(object, settings);

        entity.add(new SoundComponent(settings).setAutoPlay(bool(object, "AutoPlay", settings.isLooping())));
        return entity;
    }

    private static void node(MapObject object, SoundSettings settings) {
        ISoundService service = SoundNodes.Service();
        if (service == null)
            return;
        settings.node(SoundNodes.Default(service));
        if (!object.properties().has("Node"))
            return;
        String node = text(object, "Node");
        if (node != null && SoundNodes.Has(service, node))
            settings.node(node);
        else
            warn(object, "Node is not a node of the gain tree, " + settings.node() + " kept");
    }

    private static void priority(MapObject object, SoundSettings settings) {
        if (!object.properties().has("Priority"))
            return;
        ESoundPriority priority = SoundNodes.Priority(text(object, "Priority"));
        if (priority != null)
            settings.priority(priority);
        else
            warn(object, "Priority is not " + SoundNodes.PRIORITIES + ", "
                    + settings.priority().name().toLowerCase(Locale.ROOT) + " kept");
    }

    // The text of a property, null when it is absent, empty or not a string (the sound of a file property would not be
    // loaded with the map)
    private static String text(MapObject object, String name) {
        String text = object.properties().type(name) == EPropertyType.STRING
                ? object.properties().getString(name, "") : "";
        return text.isEmpty() ? null : text;
    }

    private static boolean bool(MapObject object, String name, boolean defaultValue) {
        MapProperties properties = object.properties();
        if (!properties.has(name))
            return defaultValue;
        if (properties.type(name) == EPropertyType.BOOL)
            return properties.getBool(name, defaultValue);
        warn(object, name + " is not a boolean, " + defaultValue + " kept");
        return defaultValue;
    }

    // Given to the settings, which refuse the values that mean nothing
    private static void number(MapObject object, String name, Consumer<Float> setting) {
        MapProperties properties = object.properties();
        if (!properties.has(name))
            return;
        EPropertyType type = properties.type(name);
        if (type != EPropertyType.FLOAT && type != EPropertyType.INT) {
            warn(object, name + " is not a number, its default kept");
            return;
        }
        try {
            setting.accept(properties.getFloat(name, Float.NaN));
        } catch (IllegalArgumentException e) {
            warn(object, name + ": " + e.getMessage() + "; its default kept");
        }
    }

    private static void warn(MapObject object, String message) {
        Logger.Warn(Logger.CATEGORY_ENTITIES, "Sound object " + object.id()
                + (object.name().isEmpty() ? "" : " (" + object.name() + ")") + ": " + message);
    }
}
