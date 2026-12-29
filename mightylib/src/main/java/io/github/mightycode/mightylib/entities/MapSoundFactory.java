package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.internal.SoundNodes;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.sounds.ESoundPriority;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.sounds.internal.SoundPriorities;

import java.util.Set;

/**
 * Makes the sound objects of a map, registered by the game under the class name of its choice
 * ({@code registry.entities().register("Sound", new MapSoundFactory())}): an entity at the box of the object carrying
 * a {@link SoundComponent}. A rectangle or an ellipse is a source that has this box as extent (a river: heard whole
 * inside, from its nearest point outside), a point a source at this point. Properties: {@code Sound} (the name of the
 * sound, required, loaded with the map), {@code Volume} (1), {@code Pitch} (1), {@code Loop} (true), {@code AutoPlay}
 * (starts with the map, as {@code Loop}), {@code Range} and {@code FullVolumeRadius} (units, the defaults of
 * {@link SoundSettings}), {@code Node} (of the gain tree: by default the one of the description of the sound, else sfx
 * if the project has it, otherwise its root), {@code Priority} (low, normal, high or always; by default the one of the
 * description, else normal). An unknown or invalid property: a WARNING, its default kept.
 */
public final class MapSoundFactory implements IEntityFactory {
    /** The property of the object that names its sound: the sound is loaded with the map, whatever the class. */
    public static final String PROPERTY = "Sound";

    private static final Set<String> KNOWN = Set.of(PROPERTY, "Volume", "Pitch", "Loop", "AutoPlay", "Range",
            "FullVolumeRadius", "Node", "Priority");

    @Override
    public Entity create(MapObject object, EntitySpawnContext context) {
        MapObjectProperties properties = new MapObjectProperties("Sound", object, KNOWN);
        Entity entity = context.place(new Entity(object.name()));
        String sound = properties.text(PROPERTY);
        if (sound == null) {
            properties.warn("no " + PROPERTY + " (a string: the name of a sound), nothing is played");
            return entity;
        }

        SoundSettings settings = new SoundSettings(sound);
        if (object.shape() != EMapObjectShape.POINT) {
            if (object.shape() == EMapObjectShape.POLYGON || object.shape() == EMapObjectShape.POLYLINE)
                properties.warn("a sound has the extent of a box: the one around its points is taken");
            if (object.rotation() != 0)
                properties.warn("the box of a sound is not turned: its rotation is ignored");
            settings.size(Math.max(0, context.width()), Math.max(0, context.height()));
        }
        properties.number("Volume", settings::volume);
        properties.number("Pitch", settings::pitch);
        properties.number("Range", settings::range);
        properties.number("FullVolumeRadius", settings::fullVolumeRadius);
        settings.loop(properties.bool("Loop", true));
        node(properties, settings);
        priority(properties, settings);

        entity.add(new SoundComponent(settings).setAutoPlay(properties.bool("AutoPlay", settings.isLooping())));
        return entity;
    }

    private static void node(MapObjectProperties properties, SoundSettings settings) {
        ISoundService service = SoundNodes.Service();
        if (service == null || !properties.has("Node"))
            return;
        String node = properties.text("Node");
        if (node != null && SoundNodes.Has(service, node))
            settings.node(node);
        else
            properties.warn("Node is not a node of the gain tree, its default kept");
    }

    private static void priority(MapObjectProperties properties, SoundSettings settings) {
        if (!properties.has("Priority"))
            return;
        ESoundPriority priority = SoundPriorities.Of(properties.text("Priority"));
        if (priority != null)
            settings.priority(priority);
        else
            properties.warn("Priority is not " + SoundPriorities.NAMES + ", its default kept");
    }
}
