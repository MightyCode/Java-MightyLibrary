package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometryCache;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.svg.SVGData;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.resources.svg.SVGGroup;
import io.github.mightycode.mightylib.resources.svg.SVGNode;
import io.github.mightycode.mightylib.resources.svg.SVGShape;
import io.github.mightycode.mightylib.resources.svg.SVGStyle;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Option;
import org.joml.Matrix3x2fc;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.integer;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.word;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

/*
 * The tree of an SVG file as read: one line per node (element, id, paths, paints), the tree in JSON in the data; svg
 * cache: the geometries built for the SVG renderers (files, levels of detail, bytes, budget, builds in progress)
 */
public final class SVGGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "svg";
    private static final String DEPTH = "depth";
    private static final String ID = "id";
    private static final String MEBIBYTES = "mebibytes";
    private static final long MEBIBYTE = 1L << 20;

    private final Supplier<Resources> resources;
    private final Supplier<SVGGeometryCache> cache;

    public SVGGenCom() {
        this(() -> Views.engine().resources());
    }

    // The resources given (tests)
    public SVGGenCom(Supplier<Resources> resources) {
        this(resources, () -> MainAccess.engine().svgGeometries(Views.engine()));
    }

    // The resources and the cache of the geometries given (tests)
    public SVGGenCom(Supplier<Resources> resources, Supplier<SVGGeometryCache> cache) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The tree of an SVG file as read: groups, shapes, paints and what was left out; the cache of the"
                        + " geometries drawn");
        this.resources = resources;
        this.cache = cache;
    }

    @Override
    protected void syntax(CommandNode root) {
        root.then(literal("cache", "The geometries of the SVG files built for their renderers, shared by the"
                        + " renderers of a file at each level of detail")
                        .executes("The files, their levels of detail and bytes, the budget, the builds in progress",
                                context -> cache())
                        .then(literal("budget", "The bytes the geometries may take: beyond it, the levels drawn the"
                                + " longest ago are dropped (built again when drawn)")
                                .then(argument(MEBIBYTES, integer(0, 1 << 20), "The budget in MiB")
                                        .executes("Change the budget, at once", context -> {
                                            int mebibytes = context.get(MEBIBYTES);
                                            SVGGeometryCache geometries = cache.get();
                                            geometries.setBudget(mebibytes * MEBIBYTE);
                                            return CommandResult.ok("SVG geometries: budget " + mebibytes
                                                    + " MiB, " + mebibytes(geometries.bytes()) + " MiB used",
                                                    describe(geometries));
                                        }))));
        root.then(argument("name", suggest(this::names), "Name of the SVGData (its file without extension)")
                .option(Option.of(DEPTH, "Levels shown below the first node (all by default)")
                        .value("levels", integer(0, Integer.MAX_VALUE)).defaultValue(Integer.MAX_VALUE))
                .option(Option.of(ID, "Show only the node of this id and its content")
                        .value("id", word()))
                .executes(context -> describe(context.get("name"), context.get(DEPTH), context.getOr(ID, null))));
    }

    // svg cache: a line per file (its levels and their states), the counters; everything in the data
    private CommandResult cache() {
        SVGGeometryCache geometries = cache.get();
        StringBuilder message = new StringBuilder("SVG geometries: ").append(geometries.entryCount())
                .append(" files, ").append(geometries.levelCount()).append(" levels, ")
                .append(mebibytes(geometries.bytes())).append(" MiB of ").append(mebibytes(geometries.budget()))
                .append(" MiB, ").append(geometries.pendingBuilds()).append(" builds in progress");
        for (SVGGeometryCache.Entry entry : geometries.entries()) {
            message.append('\n').append(entry.name()).append(':');
            int[] levels = entry.levels();
            // A file read by a renderer but not drawn yet has no level
            if (levels.length == 0)
                message.append(" no level asked");
            for (int i = 0; i < levels.length; ++i) {
                int level = levels[i];
                message.append(i == 0 ? " level " : ", level ").append(level).append(' ')
                        .append(entry.state(level));
                SVGGeometry built = entry.built(level);
                if (built != null)
                    message.append(" (").append(built.vertexCount()).append(" vertices, ")
                            .append(kibibytes(built.bytes())).append(" KiB)");
            }
        }
        return CommandResult.ok(message.toString(), describe(geometries));
    }

    private static JSONObject describe(SVGGeometryCache geometries) {
        JSONObject json = new JSONObject();
        json.put("files", geometries.entryCount());
        json.put("levels", geometries.levelCount());
        json.put("bytes", geometries.bytes());
        json.put("budget", geometries.budget());
        json.put("pendingBuilds", geometries.pendingBuilds());
        json.put("lastFrameBuilds", geometries.lastFrameBuilds());
        json.put("lastFrameNearestDraws", geometries.lastFrameNearest());
        json.put("totalBuilds", geometries.totalBuilds());
        json.put("totalFailures", geometries.totalFailures());
        json.put("totalDropped", geometries.totalDropped());
        JSONArray entries = new JSONArray();
        for (SVGGeometryCache.Entry entry : geometries.entries()) {
            JSONArray levels = new JSONArray();
            for (int level : entry.levels()) {
                JSONObject levelJson = new JSONObject();
                levelJson.put("level", level);
                levelJson.put("state", entry.state(level));
                SVGGeometry built = entry.built(level);
                if (built != null) {
                    levelJson.put("bytes", built.bytes());
                    levelJson.put("vertices", built.vertexCount());
                    levelJson.put("indices", built.indexCount());
                }
                levels.put(levelJson);
            }
            entries.put(new JSONObject().put("name", entry.name()).put("bytes", entry.bytes()).put("levels", levels));
        }
        json.put("entries", entries);
        return json;
    }

    // One decimal
    private static String mebibytes(long bytes) {
        return String.valueOf(Math.round(bytes * 10.0 / MEBIBYTE) / 10.0);
    }

    private static String kibibytes(long bytes) {
        return String.valueOf(Math.round(bytes * 10.0 / 1024) / 10.0);
    }

    private List<String> names() {
        try {
            return resources.get().getResourceNames(SVGData.class);
        } catch (RuntimeException e) {
            return Collections.emptyList();
        }
    }

    private CommandResult describe(String name, int depth, String id) {
        SVGData data;
        try {
            data = resources.get().getResource(SVGData.class, name);
        } catch (IllegalStateException e) {
            // No loader of SVGData registered: the message names it
            return CommandResult.error(e.getMessage());
        }
        if (data == null)
            return CommandResult.error("No SVGData named " + name);
        if (data.hasFailed())
            return CommandResult.error("SVGData " + name + " failed to load (see the log): its users get the fallback");
        SVGDocument document = data.document();
        if (!data.isLoaded() || document == null)
            return CommandResult.error("SVGData " + name + " is not loaded" + (data.isReferenced()
                    ? " yet (loading)" : " (no batch loads it)"));

        SVGNode start = document.root();
        if (id != null) {
            start = document.find(id);
            if (start == null)
                return CommandResult.error("No node of id " + id + " in " + name);
        }

        StringBuilder message = new StringBuilder("SVG ").append(name).append(": ")
                .append(number(document.width())).append(" x ").append(number(document.height()));
        if (document.hasViewBox())
            message.append(", viewBox ").append(number(document.viewBoxX())).append(' ')
                    .append(number(document.viewBoxY())).append(' ').append(number(document.viewBoxWidth()))
                    .append(' ').append(number(document.viewBoxHeight()));
        message.append(", ").append(document.nodeCount()).append(" nodes, ").append(document.pathCount())
                .append(" paths, ").append(document.gradients().size()).append(" gradients, ")
                .append(document.clipPaths().size()).append(" clip paths");
        if (!document.problems().isEmpty())
            message.append("\nLeft out: ").append(document.problemSummary());
        JSONObject tree = node(start, 0, depth, message);

        JSONObject result = new JSONObject();
        result.put("name", name);
        result.put("width", document.width());
        result.put("height", document.height());
        result.put("nodes", document.nodeCount());
        result.put("paths", document.pathCount());
        result.put("problems", new JSONObject(document.problems()));
        result.put("tree", tree);
        return CommandResult.ok(message.toString(), result);
    }

    // The line of the node and its children down to the depth, and its JSON
    private static JSONObject node(SVGNode node, int level, int depth, StringBuilder message) {
        JSONObject json = new JSONObject();
        json.put("element", node.element());
        if (node.id() != null)
            json.put("id", node.id());
        json.put("transform", transform(node.transform()));
        SVGStyle style = node.style();
        json.put("style", style.toString());

        message.append('\n');
        for (int i = 0; i < level; i++)
            message.append("  ");
        message.append(node.element());
        if (node.id() != null)
            message.append(" #").append(node.id());
        if (node instanceof SVGShape) {
            SVGShape shape = (SVGShape) node;
            message.append(": ").append(shape.path().commandCount()).append(" commands, fill ").append(style.fill());
            if (!style.stroke().isNone())
                message.append(", stroke ").append(style.stroke()).append(' ').append(number(style.strokeWidth()));
            json.put("commands", shape.path().commandCount());
            json.put("coordinates", shape.path().coordinateCount());
            json.put("fill", style.fill().toString());
            json.put("stroke", style.stroke().toString());
        }
        if (!node.displayed())
            message.append(" (display none)");
        else if (!style.visible())
            message.append(" (hidden)");
        if (style.opacity() < 1)
            message.append(" (opacity ").append(number(style.opacity())).append(')');
        if (style.clipPath() != null)
            message.append(" (clip-path #").append(style.clipPath().id()).append(')');

        if (node instanceof SVGGroup) {
            List<SVGNode> children = ((SVGGroup) node).children();
            JSONArray childrenJson = new JSONArray();
            if (level < depth) {
                for (SVGNode child : children)
                    childrenJson.put(node(child, level + 1, depth, message));
            } else if (!children.isEmpty()) {
                message.append(" (").append(children.size()).append(" children)");
            }
            json.put("children", childrenJson);
        }
        return json;
    }

    private static JSONArray transform(Matrix3x2fc matrix) {
        return new JSONArray().put(matrix.m00()).put(matrix.m01()).put(matrix.m10()).put(matrix.m11())
                .put(matrix.m20()).put(matrix.m21());
    }

    // 24 rather than 24.0
    private static String number(float value) {
        return value == Math.rint(value) && Math.abs(value) < 1e9 ? String.valueOf((long) value) : String.valueOf(value);
    }
}
