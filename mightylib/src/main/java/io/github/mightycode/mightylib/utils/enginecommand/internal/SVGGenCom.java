package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGAtlasPacker;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometryCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureAtlas;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureImage;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.svg.SVGAnimation;
import io.github.mightycode.mightylib.resources.svg.SVGData;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.resources.svg.SVGGroup;
import io.github.mightycode.mightylib.resources.svg.SVGNode;
import io.github.mightycode.mightylib.resources.svg.SVGShape;
import io.github.mightycode.mightylib.resources.svg.SVGStyle;
import io.github.mightycode.mightylib.resources.svg.SVGTimeCondition;
import io.github.mightycode.mightylib.resources.svg.SVGTiming;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Option;
import org.joml.Matrix3x2fc;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.integer;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.path;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.word;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

/*
 * The tree of an SVG file as read: one line per node (element, id, paths, paints), the tree in JSON in the data; svg
 * cache: the geometries built for the SVG renderers (files, levels of detail, bytes, budget, builds in progress);
 * then the animations of the file (sort, id, attribute, target, timing);
 * svg atlas: the images of the SVG renderers in texture mode (pages, images shared or of their own, bytes, budgets,
 * images made and draws in vector of the last frame), svg atlas dump: a page as a PNG (read on the main thread,
 * written by a worker)
 */
public final class SVGGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "svg";
    private static final String DEPTH = "depth";
    private static final String ID = "id";
    private static final String MEBIBYTES = "mebibytes";
    private static final long MEBIBYTE = 1L << 20;

    private static final String PAGE = "page";
    private static final String DUMP_FOLDER = "screenshots";

    private final Supplier<Resources> resources;
    private final Supplier<SVGGeometryCache> cache;
    private final Supplier<SVGTextureCache> textures;
    // Where a dump is encoded (the workers of the engine)
    private final Supplier<Executor> encoders;

    public SVGGenCom() {
        this(() -> Views.engine().resources());
    }

    // The resources given (tests)
    public SVGGenCom(Supplier<Resources> resources) {
        this(resources, () -> MainAccess.engine().svgGeometries(Views.engine()));
    }

    // The resources and the cache of the geometries given (tests)
    public SVGGenCom(Supplier<Resources> resources, Supplier<SVGGeometryCache> cache) {
        this(resources, cache, () -> MainAccess.engine().svgTextures(Views.engine()),
                () -> Views.engine().workers().executor());
    }

    // The resources, the caches of the geometries and of the textures, where a dump is encoded (tests)
    public SVGGenCom(Supplier<Resources> resources, Supplier<SVGGeometryCache> cache,
                     Supplier<SVGTextureCache> textures, Supplier<Executor> encoders) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The tree of an SVG file as read: groups, shapes, paints and what was left out; the cache of the"
                        + " geometries drawn; the atlas of the images in texture mode");
        this.resources = resources;
        this.cache = cache;
        this.textures = textures;
        this.encoders = encoders;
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
        root.then(literal("atlas", "The images of the SVG renderers in texture mode, in the pages of an atlas: shared"
                        + " by the renderers of a file at a size, or of their own when a handle is changed")
                        .executes("The pages, the images, the bytes and budgets, the images made and the draws in"
                                + " vector of the last frame", context -> atlas())
                        .then(literal("dump", "A page of the atlas as a PNG (its colors without premultiplication)")
                                .then(argument(PAGE, integer(0, Integer.MAX_VALUE), "The page (svg atlas lists them)")
                                        .executes("Write it in " + DUMP_FOLDER + " of the player data",
                                                context -> dump(context.get(PAGE), null))
                                        .then(argument("path", path(), "Where to write the PNG")
                                                .executes("Write it at this path (relative to the working folder)",
                                                        context -> dump(context.get(PAGE),
                                                                context.<Path>get("path").toFile()))))));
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
            int[] scales = entry.pixelScales();
            // A file read by a renderer but not drawn yet has no level
            if (scales.length == 0)
                message.append(" no level asked");
            String separator = " ";
            for (int scale : scales) {
                for (int level : entry.levels(scale)) {
                    message.append(separator).append("level ").append(level);
                    separator = ", ";
                    if (scale != 1)
                        message.append(" for ").append(scale).append(" pixels per virtual pixel");
                    message.append(' ').append(entry.state(level, scale));
                    SVGGeometry built = entry.built(level, scale);
                    if (built != null)
                        message.append(" (").append(built.vertexCount()).append(" vertices, ")
                                .append(kibibytes(built.bytes())).append(" KiB)");
                }
            }
        }
        return CommandResult.ok(message.toString(), describe(geometries));
    }

    // svg atlas: the counters, a line per page, a line per image; everything in the data
    private CommandResult atlas() {
        SVGTextureCache cache = textures.get();
        SVGTextureAtlas atlas = cache.backend() instanceof SVGTextureAtlas ? (SVGTextureAtlas) cache.backend() : null;
        StringBuilder message = new StringBuilder("SVG textures: ").append(cache.pageCount()).append(" pages, ")
                .append(cache.sharedCount()).append(" shared images (")
                .append(cache.handlesSharedCount()).append(" of handles), ").append(cache.ownCount())
                .append(" of their own, ").append(mebibytes(cache.bytes())).append(" MiB of ")
                .append(mebibytes(cache.budget())).append(" MiB (").append(mebibytes(cache.gpuBytes()))
                .append(" MiB on the GPU); last frame: ").append(cache.lastFrameRasterized()).append(" made, ")
                .append(cache.lastFramePixels()).append(" pixels of ").append(cache.rasterBudget()).append(", ")
                .append(cache.lastFrameFallbacks()).append(" drawn in vector, ").append(cache.pendingRequests())
                .append(" waiting");
        if (atlas == null)
            message.append("\nNo atlas: nothing is made without OpenGL");
        JSONObject data = new JSONObject();
        data.put("pages", cache.pageCount());
        data.put("ownTextures", cache.ownTextureCount());
        data.put("sharedImages", cache.sharedCount());
        data.put("handlesSharedImages", cache.handlesSharedCount());
        data.put("ownImages", cache.ownCount());
        data.put("bytes", cache.bytes());
        data.put("gpuBytes", cache.gpuBytes());
        data.put("budget", cache.budget());
        data.put("rasterBudget", cache.rasterBudget());
        data.put("lastFrameRasterized", cache.lastFrameRasterized());
        data.put("lastFramePixels", cache.lastFramePixels());
        data.put("lastFrameVectorFallbacks", cache.lastFrameFallbacks());
        data.put("pendingRequests", cache.pendingRequests());
        data.put("totalRasterized", cache.totalRasterized());
        data.put("totalDropped", cache.totalDropped());
        JSONArray pages = new JSONArray();
        if (atlas != null) {
            data.put("pageSize", atlas.pageSize());
            data.put("regions", atlas.regionCount());
            for (int slot = 0; slot < atlas.pageSlots(); ++slot) {
                if (!atlas.pageExists(slot))
                    continue;
                long used = atlas.usedTexels(slot);
                long texels = (long) atlas.pageSize() * atlas.pageSize();
                pages.put(new JSONObject().put("page", slot).put("usedTexels", used));
                message.append("\nPage ").append(slot).append(": ").append(Math.round(used * 100.0 / texels))
                        .append("% of its shelves used");
            }
        }
        data.put("pageList", pages);
        JSONArray images = new JSONArray();
        for (SVGTextureImage image : cache.images()) {
            Object placement = image.placement();
            int page = placement instanceof SVGAtlasPacker.Region ? ((SVGAtlasPacker.Region) placement).page() : -1;
            JSONObject json = new JSONObject().put("key", image.key().toString()).put("width", image.width())
                    .put("height", image.height()).put("own", image.isOwn()).put("ready", image.isReady())
                    .put("page", page);
            if (image.isReady())
                json.put("level", image.madeLevel());
            images.put(json);
            message.append('\n').append(image.isOwn() ? "own " : "shared ").append(image.key())
                    .append(image.isReady() ? ", level " + image.madeLevel() : ", not made")
                    .append(page >= 0 ? ", page " + page : placement != null ? ", own texture" : "");
        }
        data.put("images", images);
        return CommandResult.ok(message.toString(), data);
    }

    // svg atlas dump: the page read now (main thread), its PNG encoded and written by a worker
    private CommandResult dump(int page, File chosen) {
        SVGTextureCache cache = textures.get();
        if (!(cache.backend() instanceof SVGTextureAtlas))
            return CommandResult.error("No SVG atlas: nothing is made without OpenGL");
        SVGTextureAtlas atlas = (SVGTextureAtlas) cache.backend();
        if (!atlas.pageExists(page))
            return CommandResult.error("No page " + page + " in the SVG atlas (" + atlas.pageCount() + " pages:"
                    + " svg atlas lists them)");
        ByteBuffer pixels = atlas.readPage(page);
        int size = atlas.pageSize();
        File file = chosen != null ? chosen
                : Views.engine().playerData().resolve(DUMP_FOLDER + "/svg_atlas_page" + page + ".png").toFile();
        return CommandResult.later(CompletableFuture.supplyAsync(() -> {
            try {
                WritePNG(pixels, size, file);
            } catch (IOException e) {
                return CommandResult.error("SVG atlas page " + page + " not written to " + file + ": "
                        + e.getMessage());
            }
            return CommandResult.ok("SVG atlas page " + page + " written to " + file.getAbsolutePath(),
                    new JSONObject().put("path", file.getAbsolutePath()).put("page", page).put("size", size));
        }, encoders.get()));
    }

    // The texels (premultiplied, from the first row: the top of the images) as a PNG with alpha, premultiplication undone
    static void WritePNG(ByteBuffer pixels, int size, File file) throws IOException {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; ++y) {
            for (int x = 0; x < size; ++x) {
                int at = (y * size + x) * 4;
                int alpha = pixels.get(at + 3) & 0xFF;
                int argb = alpha << 24;
                for (int channel = 0; channel < 3; ++channel) {
                    int value = pixels.get(at + channel) & 0xFF;
                    int straight = alpha == 0 ? 0 : Math.min(255, Math.round(value * 255f / alpha));
                    argb |= straight << (16 - 8 * channel);
                }
                image.setRGB(x, y, argb);
            }
        }
        File parent = file.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs())
            throw new IOException("Can't create folder " + parent);
        ImageIO.write(image, "png", file);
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
            for (int scale : entry.pixelScales()) {
                for (int level : entry.levels(scale)) {
                    JSONObject levelJson = new JSONObject();
                    levelJson.put("level", level);
                    levelJson.put("pixelScale", scale);
                    levelJson.put("state", entry.state(level, scale));
                    SVGGeometry built = entry.built(level, scale);
                    if (built != null) {
                        levelJson.put("bytes", built.bytes());
                        levelJson.put("vertices", built.vertexCount());
                        levelJson.put("indices", built.indexCount());
                    }
                    levels.put(levelJson);
                }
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
                .append(document.clipPaths().size()).append(" clip paths, ").append(document.animations().size())
                .append(" animations");
        if (!document.problems().isEmpty())
            message.append("\nLeft out: ").append(document.problemSummary());
        JSONObject tree = node(start, 0, depth, message);
        JSONArray animations = animations(document, message);

        JSONObject result = new JSONObject();
        result.put("name", name);
        result.put("width", document.width());
        result.put("height", document.height());
        result.put("nodes", document.nodeCount());
        result.put("paths", document.pathCount());
        result.put("problems", new JSONObject(document.problems()));
        result.put("tree", tree);
        result.put("animations", animations);
        return CommandResult.ok(message.toString(), result);
    }

    // A line per animation of the file (its sort, id, attribute, targets, timing), and their JSON
    private static JSONArray animations(SVGDocument document, StringBuilder message) {
        JSONArray list = new JSONArray();
        if (!document.animations().isEmpty())
            message.append("\nAnimations:");
        for (SVGAnimation animation : document.animations()) {
            String type = animation.type().name().toLowerCase(Locale.ROOT);
            String attribute = animation.attribute().name().toLowerCase(Locale.ROOT).replace('_', '-');
            // The nodes animated, or the gradients (and the stop of each)
            boolean ofGradient = animation.targets().isEmpty();
            int targets = ofGradient ? animation.gradients().size() : animation.targets().size();
            String target = ofGradient ? animation.gradients().get(0)
                    + (animation.stop() >= 0 ? " stop " + animation.stop() : "") : animation.targets().get(0).toString();
            SVGTiming timing = animation.timing();
            message.append("\n  ").append(type);
            if (animation.id() != null)
                message.append(" #").append(animation.id());
            message.append(' ').append(attribute);
            if (animation.transformType() != null)
                message.append(' ').append(animation.transformType().name().toLowerCase(Locale.ROOT));
            message.append(" on ").append(target);
            if (targets > 1)
                message.append(" (+").append(targets - 1).append(ofGradient ? " gradients)" : " copies)");
            message.append(": ").append(timing);
            JSONArray begins = new JSONArray();
            for (SVGTimeCondition condition : timing.begins())
                begins.put(condition.toString());
            JSONArray ends = new JSONArray();
            for (SVGTimeCondition condition : timing.ends())
                ends.put(condition.toString());
            JSONObject json = new JSONObject().put("type", type).put("attribute", attribute)
                    .put("target", target).put("targets", targets)
                    .put("begins", begins).put("ends", ends).put("dur", Seconds(timing.duration()))
                    .put("repeatCount", Seconds(timing.repeatCount())).put("repeatDur", Seconds(timing.repeatDuration()))
                    .put("restart", timing.restart().name().toLowerCase(Locale.ROOT))
                    .put("fill", timing.freeze() ? "freeze" : "remove")
                    .put("calcMode", animation.calcMode().name().toLowerCase(Locale.ROOT))
                    .put("values", animation.valueCount()).put("additive", animation.additive())
                    .put("accumulate", animation.accumulate());
            if (animation.id() != null)
                json.put("id", animation.id());
            if (animation.transformType() != null)
                json.put("transformType", animation.transformType().name().toLowerCase(Locale.ROOT));
            list.put(json);
        }
        return list;
    }

    // A duration for the JSON: "indefinite", null when not given, else the seconds
    private static Object Seconds(float seconds) {
        if (Float.isNaN(seconds))
            return JSONObject.NULL;
        return Float.isInfinite(seconds) ? "indefinite" : seconds;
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
