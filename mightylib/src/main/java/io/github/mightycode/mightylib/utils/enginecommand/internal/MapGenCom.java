package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.entities.EntityGroup;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.internal.EntityWorlds;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.map.ImageLayer;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.MapWorld;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileChanges;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapSlice;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.resources.map.TileSetAtlas;
import io.github.mightycode.mightylib.resources.map.TileShape;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Option;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.decimal;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.integer;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

/*
 * A loaded tile map as read: map info (layers in their order and their kind, slices, tile sets, objects), map objects
 * (each object, maybe of one layer), map tile (the tile of each layer at a cell, its properties and zones, in the file
 * and in play), map changes (the tiles changed by the game in the groups made from the map, --reset), map world
 * (the maps of a world, or the neighbours of one of them and their loading state)
 */
public final class MapGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "map";
    private static final String NAME = "map";
    private static final String LAYER = "layer";
    private static final String WORLD = "world";
    private static final String RESET = "reset";
    // Cells of a layer named by the message of changes (all in the data)
    private static final int CELLS_IN_MESSAGE = 20;
    private static final String MARGIN = "margin";
    private static final String DEPTH = "depth";
    private static final int MAX_DEPTH = 100;

    private final Supplier<Resources> resources;
    private final Supplier<EntityWorlds> worlds;

    public MapGenCom() {
        this(() -> Views.engine().resources(), () -> EntityWorlds.of(Views.engine()));
    }

    // The resources and the worlds given (tests)
    MapGenCom(Supplier<Resources> resources, Supplier<EntityWorlds> worlds) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "A loaded tile map as read: its layers and slices, its objects, the tile of each layer at a cell;"
                        + " the tiles changed by the game; the maps of a world and the neighbours of one");
        this.resources = resources;
        this.worlds = worlds;
    }

    @Override
    protected void syntax(CommandNode root) {
        root.then(literal("info", "The layers in their order (tiles, objects or image), the slices, the tile sets, the"
                        + " number of objects, the properties of the map")
                .then(mapArgument().executes(context -> withMap(context.get(NAME), MapGenCom::info))));
        root.then(literal("objects", "Each object: id, name, class, shape, box in pixels of the map")
                .then(mapArgument()
                        .option(Option.of(LAYER, "Only the objects of the object layer of this id (Tiled id)")
                                .value("id", integer(0, Integer.MAX_VALUE)))
                        .executes(context -> withMap(context.get(NAME),
                                map -> objects(map, context.getOr(LAYER, null))))));
        root.then(literal("tile", "The tile of each tile layer at a cell: its type, tile set, tile and orientation,"
                        + " its properties and zones, and the one of the groups of entities that changed it")
                .then(mapArgument()
                        .then(argument("x", integer(0, Integer.MAX_VALUE), "Column of the cell, from the left")
                                .then(argument("y", integer(0, Integer.MAX_VALUE), "Row of the cell, from the top")
                                        .executes(context -> withMap(context.get(NAME),
                                                map -> tile(map, context.get("x"), context.get("y"))))))));
        root.then(literal("changes", "The tiles changed by the game in the groups of entities made from the map, by"
                        + " layer")
                .then(mapArgument()
                        .option(Option.of(RESET, "Give the map its tiles back, in the save too"))
                        .executes(context -> withMap(context.get(NAME), map -> changes(map, context.has(RESET))))));
        root.then(literal("world", "The maps of a world and their rectangle; for one map of it, its neighbours"
                        + " (within the margin, up to the depth) and their loading state")
                .then(argument(WORLD, suggest(this::worldNames), "Name of the MapWorld (its file without extension)")
                        .executes(context -> withWorld(context.get(WORLD), MapGenCom::worldMaps))
                        .then(mapArgument()
                                .executes(context -> worldNeighbours(context, 0, 1))
                                .then(argument(MARGIN, decimal(0, Float.MAX_VALUE),
                                        "Pixels between two maps that still makes them neighbours (default 0)")
                                        .executes(context -> worldNeighbours(context, context.get(MARGIN), 1))
                                        .then(argument(DEPTH, integer(0, MAX_DEPTH),
                                                "Steps from the map to its neighbours (default 1)")
                                                .executes(context -> worldNeighbours(context, context.get(MARGIN),
                                                        context.get(DEPTH))))))));
    }

    private CommandNode mapArgument() {
        return argument(NAME, suggest(this::names), "Name of the TileMap (its file without extension)");
    }

    private interface MapAction {
        CommandResult run(TileMap map);
    }

    private List<String> names() {
        try {
            return resources.get().getResourceNames(TileMap.class);
        } catch (RuntimeException e) {
            return Collections.emptyList();
        }
    }

    private CommandResult withMap(String name, MapAction action) {
        TileMap map;
        try {
            map = resources.get().getResource(TileMap.class, name);
        } catch (IllegalStateException e) {
            // No loader of TileMap registered: the message names it
            return CommandResult.error(e.getMessage());
        }
        if (map == null)
            return CommandResult.error("No TileMap named " + name);
        if (map.hasFailed())
            return CommandResult.error("TileMap " + name + " failed to load (see the log): its users get the fallback");
        if (!map.isLoaded())
            return CommandResult.error("TileMap " + name + " is not loaded" + (map.isReferenced()
                    ? " yet (loading)" : " (no batch loads it)"));
        return action.run(map);
    }

    // ---- world ----

    private interface WorldAction {
        CommandResult run(MapWorld world);
    }

    private List<String> worldNames() {
        try {
            return resources.get().getResourceNames(MapWorld.class);
        } catch (RuntimeException e) {
            return Collections.emptyList();
        }
    }

    private CommandResult withWorld(String name, WorldAction action) {
        MapWorld world;
        try {
            world = resources.get().getResource(MapWorld.class, name);
        } catch (IllegalStateException e) {
            return CommandResult.error(e.getMessage());
        }
        if (world == null)
            return CommandResult.error("No MapWorld named " + name);
        if (world.hasFailed())
            return CommandResult.error("MapWorld " + name + " failed to load (see the log)");
        if (!world.isLoaded())
            return CommandResult.error("MapWorld " + name + " is not loaded" + (world.isReferenced()
                    ? " yet (loading)" : " (nothing holds it: a MapWorldPreloader, a batch)"));
        return action.run(world);
    }

    private static JSONObject describe(MapWorld.Placement placement) {
        return new JSONObject().put("map", placement.mapName()).put("path", placement.path())
                .put("x", placement.x()).put("y", placement.y())
                .put("width", placement.width()).put("height", placement.height());
    }

    private static String rectangle(MapWorld.Placement placement) {
        return "(" + placement.x() + ", " + placement.y() + ") " + placement.width() + " x " + placement.height();
    }

    private static CommandResult worldMaps(MapWorld world) {
        StringBuilder message = new StringBuilder("World ").append(world.getDataName()).append(": ")
                .append(world.placements().size()).append(" maps");
        JSONArray maps = new JSONArray();
        for (MapWorld.Placement placement : world.placements()) {
            message.append('\n').append(placement.mapName()).append(' ').append(rectangle(placement));
            maps.put(describe(placement));
        }

        return CommandResult.ok(message.toString(), new JSONObject().put("world", world.getDataName())
                .put("maps", maps));
    }

    private CommandResult worldNeighbours(CommandContext context, double margin, int depth) {
        String mapName = context.get(NAME);
        return withWorld(context.get(WORLD), world -> neighbours(world, mapName, (float) margin, depth));
    }

    private CommandResult neighbours(MapWorld world, String mapName, float margin, int depth) {
        MapWorld.Placement placement = world.placement(mapName);
        if (placement == null)
            return CommandResult.error("The world " + world.getDataName() + " has no map " + mapName);

        // The depth of each neighbour: the rings come one after the other
        List<MapWorld.Placement> found = new ArrayList<>();
        int[] ringEnds = new int[depth + 1];
        for (int step = 1; step <= depth; ++step) {
            world.neighbours(mapName, margin, step, found);
            ringEnds[step] = found.size();
        }

        StringBuilder message = new StringBuilder("Map ").append(mapName).append(' ').append(rectangle(placement))
                .append(" in ").append(world.getDataName()).append(": ").append(found.size())
                .append(" neighbours (margin ").append(Ppu(margin)).append(", depth ").append(depth).append(')');
        JSONArray neighbours = new JSONArray();
        int ring = 1;
        for (int i = 0; i < found.size(); ++i) {
            while (i >= ringEnds[ring])
                ++ring;

            MapWorld.Placement neighbour = found.get(i);
            String state = state(neighbour.mapName());
            message.append('\n').append(neighbour.mapName()).append(" (depth ").append(ring).append(") ")
                    .append(rectangle(neighbour)).append(": ").append(state);
            neighbours.put(describe(neighbour).put("depth", ring).put("state", state));
        }

        return CommandResult.ok(message.toString(), new JSONObject().put("world", world.getDataName())
                .put("map", describe(placement).put("state", state(mapName)))
                .put("margin", margin).put("depth", depth).put("neighbours", neighbours));
    }

    // loaded, loading, failed, not loaded, or missing (not a registered tile map)
    private String state(String mapName) {
        TileMap map = resources.get().getResource(TileMap.class, mapName);
        if (map == null)
            return "missing";
        if (map.hasFailed())
            return "failed";
        if (map.isLoaded())
            return "loaded";
        return map.isReferenced() ? "loading" : "not loaded";
    }

    // ---- info ----

    // A whole number without its decimals
    private static String Ppu(float pixelsPerUnit) {
        return pixelsPerUnit == Math.rint(pixelsPerUnit) ? String.valueOf((long) pixelsPerUnit)
                : String.valueOf(pixelsPerUnit);
    }

    private static CommandResult info(TileMap map) {
        TileSetAtlas atlas = map.tileSetAtlas();
        StringBuilder message = new StringBuilder("Map ").append(map.getDataName()).append(": ")
                .append(map.mapWidth()).append(" x ").append(map.mapHeight()).append(" tiles of ")
                .append(map.tileWidth()).append(" x ").append(map.tileHeight()).append(", ")
                .append(map.layers().size()).append(" layers, ").append(map.slices().size()).append(" slices, ")
                .append(atlas.getNumberTileset()).append(" tile sets drawn, ").append(map.objectCount())
                .append(" objects, ").append(Ppu(map.pixelsPerUnit())).append(" pixels per unit");
        if (!map.properties().className().isEmpty())
            message.append(", class ").append(map.properties().className());
        boolean parallaxOrigin = map.parallaxOriginX() != 0 || map.parallaxOriginY() != 0;
        if (parallaxOrigin)
            message.append(", parallax origin ").append(map.parallaxOriginX()).append(", ")
                    .append(map.parallaxOriginY());

        JSONArray layers = new JSONArray();
        for (MapLayer layer : map.layers()) {
            message.append("\nlayer ").append(layer.index()).append(": ").append(kind(layer)).append(' ')
                    .append(layer.name().isEmpty() ? "(no name)" : layer.name()).append(" (id ").append(layer.id())
                    .append(')');
            if (layer instanceof ObjectLayer)
                message.append(": ").append(((ObjectLayer) layer).objects().size()).append(" objects");
            if (layer instanceof ImageLayer)
                message.append(": ").append(((ImageLayer) layer).image().getDataName())
                        .append(repetition((ImageLayer) layer));
            if (!layer.isVisible())
                message.append(", hidden");
            layers.put(describe(layer));
        }

        JSONArray slices = new JSONArray();
        for (TileMapSlice slice : map.slices()) {
            message.append('\n').append(slice);
            JSONObject json = new JSONObject().put("index", slice.index())
                    .put("tileLayers", new JSONArray().put(slice.firstTileLayer()).put(slice.lastTileLayer()))
                    .put("layers", new JSONArray().put(slice.firstLayerIndex()).put(slice.lastLayerIndex()));
            drawingAttributes(slice, message, json);
            slices.put(json);
        }

        JSONArray tileSets = new JSONArray();
        for (int i = 0; i < atlas.getNumberTileset(); ++i) {
            TileSet tileSet = atlas.getTileSet(i);
            message.append("\ntile set ").append(tileSet.getDataName()).append(" from id ").append(atlas.getStartId(i));
            float tilePixelsPerUnit = tileSet.pixelsPerUnit();
            message.append(", ").append(tilePixelsPerUnit > 0f ? Ppu(tilePixelsPerUnit) + " pixels per unit"
                    : "pixels per unit of the camera");
            tileSets.put(new JSONObject().put("name", tileSet.getDataName()).put("startId", atlas.getStartId(i))
                    .put("texture", tileSet.texture()).put("pixelsPerUnit", tilePixelsPerUnit));
        }

        JSONObject data = new JSONObject()
                .put("name", map.getDataName())
                .put("size", new JSONArray().put(map.mapWidth()).put(map.mapHeight()))
                .put("tileSize", new JSONArray().put(map.tileWidth()).put(map.tileHeight()))
                .put("pixelsPerUnit", map.pixelsPerUnit())
                .put("layers", layers)
                .put("slices", slices)
                .put("tileSets", tileSets)
                .put("objects", map.objectCount())
                .put("class", map.properties().className())
                .put("properties", values(map.properties()));
        if (parallaxOrigin)
            data.put("parallaxOrigin", new JSONArray().put(map.parallaxOriginX()).put(map.parallaxOriginY()));
        return CommandResult.ok(message.toString(), data);
    }

    // The drawing attributes of a slice that are not the default ones
    private static void drawingAttributes(TileMapSlice slice, StringBuilder message, JSONObject json) {
        if (slice.opacity() != 1) {
            message.append(", opacity ").append(slice.opacity());
            json.put("opacity", slice.opacity());
        }
        if (slice.tintArgb() != 0xFFFFFFFF) {
            String tint = String.format("#%08X", slice.tintArgb());
            message.append(", tint ").append(tint);
            json.put("tint", tint);
        }
        if (slice.offsetX() != 0 || slice.offsetY() != 0) {
            message.append(", offset ").append(slice.offsetX()).append(", ").append(slice.offsetY());
            json.put("offset", new JSONArray().put(slice.offsetX()).put(slice.offsetY()));
        }
        if (slice.parallaxX() != 1 || slice.parallaxY() != 1) {
            message.append(", parallax ").append(slice.parallaxX()).append(", ").append(slice.parallaxY());
            json.put("parallax", new JSONArray().put(slice.parallaxX()).put(slice.parallaxY()));
        }
        if (slice.lightReception() != null) {
            message.append(", light ").append(slice.lightReception());
            json.put("light", slice.lightReception().name());
        }
    }

    // The values of properties, name -> {type, value}: the class goes in the "class" of the element
    private static JSONObject values(MapProperties properties) {
        return properties.toJSON().getJSONObject("properties");
    }

    private static String kind(MapLayer layer) {
        if (layer instanceof TileLayer)
            return "tiles";
        if (layer instanceof ImageLayer)
            return "image";
        return layer instanceof ObjectLayer ? "objects" : layer.getClass().getSimpleName();
    }

    private static JSONObject describe(MapLayer layer) {
        JSONObject json = new JSONObject()
                .put("index", layer.index())
                .put("id", layer.id())
                .put("name", layer.name())
                .put("kind", kind(layer))
                .put("class", layer.className())
                .put("visible", layer.isVisible())
                .put("opacity", layer.opacity())
                .put("offset", new JSONArray().put(layer.offsetX()).put(layer.offsetY()))
                .put("properties", values(layer.properties()));
        if (layer instanceof TileLayer)
            json.put("tileLayer", ((TileLayer) layer).tileLayerNumber());
        if (layer instanceof ObjectLayer)
            json.put("objects", ((ObjectLayer) layer).objects().size());
        if (layer instanceof ImageLayer) {
            ImageLayer image = (ImageLayer) layer;
            json.put("image", image.image().getDataName())
                    .put("repeat", new JSONArray().put(image.repeatsX()).put(image.repeatsY()));
        }
        return json;
    }

    private static String repetition(ImageLayer layer) {
        if (!layer.repeatsX() && !layer.repeatsY())
            return "";
        return ", repeated in " + (layer.repeatsX() ? "x" : "") + (layer.repeatsX() && layer.repeatsY() ? " and " : "")
                + (layer.repeatsY() ? "y" : "");
    }

    // ---- objects ----

    private static CommandResult objects(TileMap map, Integer layerId) {
        StringBuilder message = new StringBuilder();
        JSONArray objects = new JSONArray();
        int count = 0;
        boolean layerFound = false;
        for (MapLayer layer : map.layers()) {
            if (!(layer instanceof ObjectLayer) || (layerId != null && layer.id() != layerId))
                continue;
            layerFound = true;
            for (MapObject object : ((ObjectLayer) layer).objects()) {
                ++count;
                message.append('\n').append(object);
                objects.put(describe(object, layer));
            }
        }
        if (layerId != null && !layerFound)
            return CommandResult.error("No object layer of id " + layerId + " in " + map.getDataName());

        String head = "Map " + map.getDataName() + ": " + count + " objects"
                + (layerId == null ? "" : " in the layer " + layerId);
        return CommandResult.ok(head + message, new JSONObject().put("name", map.getDataName()).put("objects", objects));
    }

    private static JSONObject describe(MapObject object, MapLayer layer) {
        JSONObject json = new JSONObject()
                .put("id", object.id())
                .put("name", object.name())
                .put("class", object.className())
                .put("shape", object.shape().name())
                .put("layer", layer.id())
                .put("box", new JSONArray().put(object.x()).put(object.y()).put(object.width()).put(object.height()))
                .put("rotation", object.rotation())
                .put("visible", object.isVisible())
                .put("properties", values(object.properties()));
        if (object.tileSet() != null)
            json.put("tile", new JSONObject().put("tileSet", object.tileSet().getDataName())
                    .put("tile", object.tileId()).put("orientation", object.tileOrientation()));
        return json;
    }

    // ---- tile ----

    private CommandResult tile(TileMap map, int x, int y) {
        if (x >= map.mapWidth() || y >= map.mapHeight())
            return CommandResult.error("Cell " + x + ", " + y + " outside the map " + map.getDataName() + " of "
                    + map.mapWidth() + " x " + map.mapHeight());

        List<EntityGroup> groups = groupsOf(map);
        StringBuilder message = new StringBuilder("Map ").append(map.getDataName()).append(", cell ").append(x)
                .append(", ").append(y).append(':');
        JSONArray tiles = new JSONArray();
        for (int layer = 0; layer < map.tileLayerCount(); ++layer) {
            TileLayer tileLayer = map.tileLayer(layer);
            int type = map.getTileType(layer, x, y);
            message.append("\nlayer ").append(layer).append(' ').append(tileLayer.name()).append(": ");
            JSONObject json = new JSONObject().put("tileLayer", layer).put("name", tileLayer.name()).put("type", type);
            describeTile(map, type, message, json);

            JSONArray inPlay = new JSONArray();
            for (EntityGroup group : groups) {
                int played = group.tiles().getTileType(layer, x, y);
                JSONObject own = describe(group).put("type", played);
                if (played == type) {
                    inPlay.put(own);
                    continue;
                }
                message.append("\n  changed in ").append(name(group)).append(": ");
                describeTile(map, played, message, own);
                inPlay.put(own);
            }
            tiles.put(json.put("inPlay", inPlay));
        }
        return CommandResult.ok(message.toString(), new JSONObject().put("name", map.getDataName())
                .put("cell", new JSONArray().put(x).put(y)).put("tiles", tiles));
    }

    private static void describeTile(TileMap map, int type, StringBuilder message, JSONObject json) {
        TileSetAtlas atlas = map.tileSetAtlas();
        int index = atlas.getTileSetIndexRelatedTo(type);
        if (type < 0 || index < 0) {
            message.append(type < 0 ? "empty" : "type " + type + " of no tile set");
            return;
        }

        TileSet tileSet = atlas.getTileSet(index);
        int raw = type - atlas.getStartId(index);
        int tile = tileSet.getConvertedId(raw);
        int orientation = tileSet.getTileOrientation(raw);
        List<TileShape> zones = map.tileShapesOfType(type);
        message.append("tile ").append(tile).append(" of ").append(tileSet.getDataName());
        if (orientation != 0)
            message.append(", orientation ").append(orientation);
        if (!map.tilePropertiesOfType(type).isEmpty() || !map.tilePropertiesOfType(type).className().isEmpty())
            message.append(", ").append(map.tilePropertiesOfType(type));
        if (!zones.isEmpty())
            message.append(", ").append(zones.size()).append(" zones");

        JSONArray shapes = new JSONArray();
        for (TileShape zone : zones)
            shapes.put(new JSONObject().put("name", zone.name()).put("shape", zone.shape().name())
                    .put("box", new JSONArray().put(zone.x()).put(zone.y()).put(zone.width()).put(zone.height())));
        json.put("tileSet", tileSet.getDataName()).put("tile", tile).put("orientation", orientation)
                .put("class", map.tilePropertiesOfType(type).className())
                .put("properties", values(map.tilePropertiesOfType(type))).put("zones", shapes);
    }

    // ---- changes ----

    // The groups alive made from the map, in all the worlds
    private List<EntityGroup> groupsOf(TileMap map) {
        List<EntityGroup> found = new ArrayList<>();
        for (EntityWorld world : worlds.get().worlds()) {
            for (EntityGroup group : world.groups()) {
                if (group.map() == map)
                    found.add(group);
            }
        }
        return found;
    }

    private static JSONObject describe(EntityGroup group) {
        return new JSONObject().put("world", group.world().name()).put("group", group.name());
    }

    private static String name(EntityGroup group) {
        return "the group " + group.name() + " of the world " + group.world().name();
    }

    private CommandResult changes(TileMap map, boolean reset) {
        List<EntityGroup> groups = groupsOf(map);
        if (groups.isEmpty())
            return CommandResult.error("No group of entities is made from " + map.getDataName()
                    + ": entities state gives the tiles kept for a map not in play");

        StringBuilder message = new StringBuilder("Map ").append(map.getDataName()).append(':');
        JSONArray inPlay = new JSONArray();
        // Two groups of the same name share their changes: given once
        Set<TileChanges> given = Collections.newSetFromMap(new IdentityHashMap<>());
        for (EntityGroup group : groups) {
            TileChanges changes = group.tiles().changes();
            if (!given.add(changes))
                continue;

            message.append('\n').append(name(group)).append(": ").append(changes.count()).append(" tiles changed");
            JSONArray layers = changes.toJson();
            for (int i = 0; i < layers.length(); ++i)
                describeChanges(map, layers.getJSONObject(i), message);
            inPlay.put(describe(group).put("count", changes.count()).put("tiles", layers));
            if (reset && !changes.isEmpty()) {
                changes.clear();
                message.append("\n  reset: the tiles of the map again");
            }
        }
        return CommandResult.ok(message.toString(), new JSONObject().put("name", map.getDataName())
                .put("reset", reset).put("inPlay", inPlay));
    }

    // The cells of a layer given the tiles of one tile set, or emptied: a part of TileChanges.toJson
    private static void describeChanges(TileMap map, JSONObject json, StringBuilder message) {
        TileLayer layer = null;
        for (int number = 0; number < map.tileLayerCount() && layer == null; ++number) {
            TileLayer candidate = map.tileLayer(number);
            if (json.has("layer") ? candidate.id() == json.getInt("layer") : number == json.getInt("tileLayer"))
                layer = candidate;
        }

        boolean emptied = !json.has("tileset");
        JSONArray cells = json.getJSONArray("cells");
        int length = emptied ? 2 : 4;
        int count = cells.length() / length;
        message.append("\n  layer ");
        if (layer == null)
            message.append(json.has("layer") ? "of id " + json.getInt("layer") : json.getInt("tileLayer"))
                    .append(" (no longer in the map)");
        else
            message.append(layer.tileLayerNumber()).append(' ').append(layer.name());
        message.append(": ").append(count).append(emptied ? " emptied:" : " of " + json.getString("tileset") + ":");
        for (int i = 0; i < Math.min(count, CELLS_IN_MESSAGE); ++i) {
            message.append(i == 0 ? " " : ", ").append('(').append(cells.getInt(length * i)).append(", ")
                    .append(cells.getInt(length * i + 1)).append(')');
            if (!emptied)
                message.append(" tile ").append(cells.getInt(length * i + 2));
        }
        if (count > CELLS_IN_MESSAGE)
            message.append("...");
    }
}
