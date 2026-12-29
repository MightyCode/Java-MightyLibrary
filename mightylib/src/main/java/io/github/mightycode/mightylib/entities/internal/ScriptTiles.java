package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityGroup;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.resources.map.TileSetAtlas;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

/** The module {@code tiles} of the scripts: the tiles in play of the map the calling entity comes from. */
public final class ScriptTiles {
    public static final String MODULE = "tiles";

    private ScriptTiles() {}

    public static void Register(ScriptingSection scripting) {
        scripting.module(MODULE)
                .function("get", Cell("The tile of a layer (its name) at a cell of the map of the calling entity "
                                + "(column and row from 0, as in Tiled): its tile set, its place in it and its "
                                + "orientation (0 as drawn), nil for an empty cell")
                                .returnsOptional("tileset", EScriptType.SYMBOL)
                                .returnsOptional("tile", EScriptType.INTEGER)
                                .returnsOptional("orientation", EScriptType.INTEGER),
                        ScriptTiles::Get)
                .function("set", Cell("Changes the tile of a layer at a cell, for the drawing, the collisions and the "
                                + "lights; kept with the states of the entities, so in the save. The tile set is one "
                                + "that a layer of the map draws; orientation: flip * 4 + rotation, 0 when left out")
                                .argument("tileset", EScriptType.SYMBOL).argument("tile", EScriptType.INTEGER)
                                .optional("orientation", EScriptType.INTEGER),
                        ScriptTiles::Set)
                .function("clear", Cell("Empties a cell of a layer (a wall broken), as tiles.set"),
                        call -> Change(call, Tiles(call, "clear"), "clear", -1))
                .function("cell", ScriptSignature.of("The column and the row of the map of the calling entity at this "
                                + "point (units), outside of the map too")
                                .argument("x", EScriptType.NUMBER).argument("y", EScriptType.NUMBER)
                                .returns("column", EScriptType.INTEGER).returns("row", EScriptType.INTEGER),
                        ScriptTiles::CellAt);
    }

    private static ScriptSignature Cell(String description) {
        return ScriptSignature.of(description).argument("layer", EScriptType.SYMBOL)
                .argument("column", EScriptType.INTEGER).argument("row", EScriptType.INTEGER);
    }

    private static EntityGroup Group(IHostCall call, String function) {
        Entity caller = ScriptComponent.callingEntity(call);
        EntityGroup group = caller == null ? null : caller.group();
        if (group == null)
            throw new ScriptException("tiles." + function + ": " + (caller == null ? "called by no entity"
                    : "the entity " + caller.name() + " comes from no map"));
        return group;
    }

    private static TileMapInstance Tiles(IHostCall call, String function) {
        return Group(call, function).tiles();
    }

    private static void Get(IHostCall call) {
        TileMapInstance tiles = Tiles(call, "get");
        TileMap map = tiles.map();
        int layer = Layer(call, map, "get");
        CheckCell(call, map, "get");

        int type = tiles.getTileType(layer, call.intValue(1), call.intValue(2));
        TileSetAtlas atlas = map.tileSetAtlas();
        int index = atlas.getTileSetIndexRelatedTo(type);
        if (index < 0) {
            call.resultNone();
            call.resultNone();
            call.resultNone();
            return;
        }
        TileSet tileSet = atlas.getTileSet(index);
        int raw = type - atlas.getStartId(index);
        call.resultSymbol(call.service().symbol(map.tilesetName(index)));
        call.result((long) tileSet.getConvertedId(raw));
        call.result((long) tileSet.getTileOrientation(raw));
    }

    private static void Set(IHostCall call) {
        TileMapInstance tiles = Tiles(call, "set");
        String tileset = call.service().symbolName(call.symbol(3));
        int tile = call.intValue(4), orientation = call.has(5) ? call.intValue(5) : 0;
        int type = tiles.map().tileType(tileset, tile, orientation);
        if (type < 0)
            throw new ScriptException("tiles.set: " + Refusal(tiles.map(), tileset, tile, orientation));
        Change(call, tiles, "set", type);
    }

    private static void Change(IHostCall call, TileMapInstance tiles, String function, int type) {
        int layer = Layer(call, tiles.map(), function);
        CheckCell(call, tiles.map(), function);
        tiles.setTileType(layer, call.intValue(1), call.intValue(2), type);
    }

    // What the map lacks for the tile
    private static String Refusal(TileMap map, String tileset, int tile, int orientation) {
        StringBuilder known = new StringBuilder();
        TileSetAtlas atlas = map.tileSetAtlas();
        for (int index = 0; index < atlas.getNumberTileset(); ++index) {
            String name = map.tilesetName(index);
            if (name.equals(tileset) || atlas.getTileSet(index).getDataName().equals(tileset))
                return "the tile set " + tileset + " has no tile " + tile + " of orientation " + orientation;
            known.append(known.length() == 0 ? "" : ", ").append(name);
        }
        return "no layer of the map " + map.getDataName() + " draws the tile set " + tileset + " (" + known + ")";
    }

    // The number of the tile layer of this name, the only one
    private static int Layer(IHostCall call, TileMap map, String function) {
        String name = call.service().symbolName(call.symbol(0));
        int found = -1;
        for (int number = 0; number < map.tileLayerCount(); ++number) {
            if (!map.tileLayer(number).name().equals(name))
                continue;
            if (found >= 0)
                throw new ScriptException("tiles." + function + ": the map " + map.getDataName()
                        + " has several tile layers named " + name);
            found = number;
        }
        if (found < 0)
            throw new ScriptException("tiles." + function + ": the map " + map.getDataName()
                    + " has no tile layer named " + name);
        return found;
    }

    private static void CheckCell(IHostCall call, TileMap map, String function) {
        int column = call.intValue(1), row = call.intValue(2);
        if (column < 0 || row < 0 || column >= map.mapWidth() || row >= map.mapHeight())
            throw new ScriptException("tiles." + function + ": the cell " + column + ", " + row
                    + " is outside of the map " + map.getDataName() + " of " + map.mapWidth() + " x "
                    + map.mapHeight());
    }

    private static void CellAt(IHostCall call) {
        EntityGroup group = Group(call, "cell");
        TileMap map = group.map();
        float pixels = map.pixelsPerUnit();
        call.result((long) Math.floor((call.number(0) - group.offsetX()) * pixels / map.tileWidth()));
        call.result((long) Math.floor((call.number(1) - group.offsetY()) * pixels / map.tileHeight()));
    }
}
