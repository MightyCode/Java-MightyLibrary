package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.IDeclaredState;
import io.github.mightycode.mightylib.entities.TilesComponent;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

import static io.github.mightycode.mightylib.entities.internal.ScriptChecks.Check;

/**
 * The tiles a script declares for its entities ({@code components = { tiles = { set = "dungeon", tiles = {31, 33} } }}):
 * a {@link TilesComponent}, drawn with a window; its methods on {@code self.tiles}.
 */
public final class TilesDeclaration {
    /** The fields of the declarable {@code tiles}. */
    public static final ScriptFields FIELDS = ScriptFields.of("Tiles of a sheet that fill the entity, whatever its "
                    + "size: self.tiles")
            .field("set", EScriptFieldType.STRING, "The name of the set of animations of the tiles, required: the "
                    + "name of a tile set of Tiled (.tsj)")
            .field("tiles", EScriptFieldType.NUMBERS, "The tiles, row after row, required: their ids in Tiled (the "
                    + "index of a clip of the set, from 0), -1 for an empty cell")
            .field("columns", EScriptFieldType.INTEGER, "The number of tiles in a row; all of them on one row by "
                    + "default")
            .field("borders", EScriptFieldType.NUMBERS, "{left, top, right, bottom}: the columns and the rows of "
                    + "tiles that stay at the edges, the others repeated between them; {0, 0, 0, 0} by default")
            .field("offset", EScriptFieldType.NUMBERS, "{x, y}: drawn from the top left corner of the entity plus "
                    + "this offset, units; {0, 0} by default")
            .field("size", EScriptFieldType.NUMBERS, "{width, height}: the size filled, units; the size of the "
                    + "entity by default");

    private TilesDeclaration() {}

    /**
     * The reader of the declarable: the component, its values checked. Main thread.
     * @throws ScriptException for a value refused: at the line of the components of the script
     */
    public static EntityComponent Make(Entity entity, DeclaredFields fields) {
        String set = fields.string("set", "");
        if (set.isEmpty())
            throw new ScriptException("set: the name of a set of animations is required");
        int[] tiles = Integers(fields, "tiles");
        if (tiles == null)
            throw new ScriptException("tiles: a list of tiles is required");
        long columns = fields.integer("columns", tiles.length);
        if (fields.has("columns") && (columns < 1 || columns > Integer.MAX_VALUE))
            throw new ScriptException("columns: at least 1 column, got " + columns);
        int[] borders = Integers(fields, "borders");
        if (borders != null && borders.length != 4)
            throw new ScriptException("borders: 4 numbers {left, top, right, bottom}, got " + borders.length);
        float[] offset = Pair(fields, "offset", "{x, y}");
        float[] size = Pair(fields, "size", "{width, height}");

        Resources resources = EntitiesAccess.scriptSpawns().resourcesOf(entity);
        if (resources == null || !resources.isExistingResource(AnimationSetData.class, set))
            throw new ScriptException("set: no set of animations '" + set + "'");
        AnimationSetData data = resources.getResource(AnimationSetData.class, set);
        TilesComponent component;
        try {
            // An empty list: refused as a pattern without tile, whatever its columns
            component = TilesComponent.of(data, Math.max(1, (int) columns), tiles);
        } catch (IllegalArgumentException e) {
            throw new ScriptException("tiles: " + e.getMessage());
        } catch (IllegalStateException e) {
            // No view to draw it through: a mistake of the script or of its caller, said as such
            throw new ScriptException(e.getMessage());
        }
        try {
            if (borders != null)
                Check(() -> component.setBorders(borders[0], borders[1], borders[2], borders[3]), "borders");
            if (size != null)
                Check(() -> component.setSize(size[0], size[1]), "size");
        } catch (ScriptException e) {
            // Its component is never added to the entity, which would unload it
            if (component.renderer() != null)
                component.renderer().unload();
            throw e;
        }
        return offset == null ? component : component.setOffset(offset[0], offset[1]);
    }

    // The list of integers of the field, null when it is not written
    private static int[] Integers(DeclaredFields fields, String field) {
        double[] values = fields.numbers(field);
        if (values == null)
            return null;
        int[] integers = new int[values.length];
        for (int i = 0; i < values.length; ++i) {
            integers[i] = (int) values[i];
            if (integers[i] != values[i])
                throw new ScriptException(field + ": integers expected, got " + values[i]);
        }
        return integers;
    }

    // Two finite numbers, null when the field is not written
    private static float[] Pair(DeclaredFields fields, String field, String shape) {
        double[] values = fields.numbers(field);
        if (values == null)
            return null;
        if (values.length != 2)
            throw new ScriptException(field + ": 2 numbers " + shape + ", got " + values.length);
        float[] pair = {(float) values[0], (float) values[1]};
        if (!Float.isFinite(pair[0]) || !Float.isFinite(pair[1]))
            throw new ScriptException(field + ": finite numbers");
        return pair;
    }

    private static IDeclaredState Keep(TilesComponent previous, DeclaredFields before) {
        return (component, fields) -> EntitiesAccess.componentStates().copyTiles((TilesComponent) component, previous,
                fields.isSame(before, "offset"), fields.isSame(before, "size"));
    }

    /** The methods of {@code self.tiles}, with the refusals of the declaration. */
    static void Register(ScriptingSection scripting) {
        scripting.component(TilesComponent.class, "tiles")
                .function("cutTo", ScriptSignature.of("Draws only what is between these limits of the world, units, "
                                + "nil for no limit on a side: they do not move with the entity, which slides behind "
                                + "them; without argument, all of it again. The drawing only, not the body")
                                .optional("left", EScriptType.NUMBER).optional("top", EScriptType.NUMBER)
                                .optional("right", EScriptType.NUMBER).optional("bottom", EScriptType.NUMBER),
                        TilesDeclaration::CutTo)
                .function("isVisible", ScriptSignature.of("Drawn or not").returns("visible", EScriptType.BOOLEAN),
                        (tiles, call) -> call.result(tiles.isVisible()))
                .function("setVisible", ScriptSignature.of("Draws the tiles or not")
                                .argument("visible", EScriptType.BOOLEAN),
                        (tiles, call) -> tiles.setVisible(call.bool(0)))
                .function("setSize", ScriptSignature.of("The size filled with tiles, units, instead of the size of "
                                + "the entity").argument("width", EScriptType.NUMBER)
                                .argument("height", EScriptType.NUMBER),
                        (tiles, call) -> {
                            try {
                                tiles.setSize((float) call.number(0), (float) call.number(1));
                            } catch (IllegalArgumentException e) {
                                throw new ScriptException("tiles:setSize: " + e.getMessage());
                            }
                        })
                .function("setOffset", ScriptSignature.of("Draws from the top left corner of the entity plus this "
                                + "offset, units").argument("x", EScriptType.NUMBER).argument("y", EScriptType.NUMBER),
                        (tiles, call) -> tiles.setOffset((float) call.number(0), (float) call.number(1)));
        scripting.declarable("tiles", FIELDS,
                new KeepingReader<>(TilesDeclaration::Make, TilesComponent.class, TilesDeclaration::Keep));
    }

    // Called at each tick by some scripts: nothing allocated
    private static void CutTo(TilesComponent tiles, IHostCall call) {
        try {
            tiles.cutTo((float) call.number(0, Double.NEGATIVE_INFINITY),
                    (float) call.number(1, Double.NEGATIVE_INFINITY), (float) call.number(2, Double.POSITIVE_INFINITY),
                    (float) call.number(3, Double.POSITIVE_INFINITY));
        } catch (IllegalArgumentException e) {
            throw new ScriptException("tiles:cutTo: " + e.getMessage());
        }
    }
}
