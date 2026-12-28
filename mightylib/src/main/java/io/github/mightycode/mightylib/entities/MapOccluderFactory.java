package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.internal.OccluderDeclaration;
import io.github.mightycode.mightylib.entities.internal.TileBoxes;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.EPropertyType;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.utils.Logger;

/**
 * Makes the occluder objects of a map, registered by the game under the class name of its choice
 * ({@code registry.entities().register("Occluder", new MapOccluderFactory())}): an entity at the box of the object
 * carrying an {@link Occluder2DComponent}, which stops the light of the lights with shadows. A rectangle is the
 * occluder, turned as in the editor; a tile object gives the collision boxes drawn on its tile (the whole object
 * without box), not turned; the box of an ellipse, a polygon or a polyline is used (a WARNING). Property:
 * {@code Enabled} (true). An unknown or invalid property, a point: a WARNING, ignored.
 */
public final class MapOccluderFactory implements IEntityFactory {
    private static final String ENABLED = "Enabled";

    @Override
    public Entity create(MapObject object, EntitySpawnContext context) {
        MapProperties properties = object.properties();
        for (String name : properties.names()) {
            if (!name.equals(ENABLED))
                warn(object, "unknown property " + name + ", ignored");
        }

        Entity entity = context.place(new Entity(object.name()));
        Occluder2DComponent occluder = new Occluder2DComponent();
        if (object.shape() == EMapObjectShape.TILE) {
            OccluderDeclaration.Fill(occluder, TileBoxes.Of(entity, object, object.tileId()));
        } else {
            if (object.shape() == EMapObjectShape.POINT)
                warn(object, "a point stops no light");
            else if (object.shape() != EMapObjectShape.RECTANGLE)
                warn(object, "not a rectangle (" + object.shape() + "), its box is used");
            if (object.rotation() != 0)
                turn(object, context, occluder);
        }

        if (properties.has(ENABLED)) {
            if (properties.type(ENABLED) == EPropertyType.BOOL)
                occluder.setEnabled(properties.getBool(ENABLED, true));
            else
                warn(object, "Enabled is not a boolean, true kept");
        }
        entity.add(occluder);
        return entity;
    }

    // The editor turns a box around the point it is placed at, the occluder around its center: moved there
    private static void turn(MapObject object, EntitySpawnContext context, Occluder2DComponent occluder) {
        float[] center = new float[2];
        MapObjectPoints.anchor(object, context.map().pixelsPerUnit(), context.group().offsetX(),
                context.group().offsetY(), center);
        occluder.setOffset(center[0] - context.width() / 2 - context.x(), center[1] - context.height() / 2 - context.y())
                .setRotation((float) Math.toRadians(object.rotation()));
    }

    private static void warn(MapObject object, String message) {
        Logger.Warn(Logger.CATEGORY_ENTITIES, "Occluder object " + object.id()
                + (object.name().isEmpty() ? "" : " (" + object.name() + ")") + ": " + message);
    }
}
