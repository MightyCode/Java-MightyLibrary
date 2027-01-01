package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometryCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureImage;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.WorkersTestAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.resources.svg.SVGData;
import io.github.mightycode.mightylib.resources.svg.SVGDataLoader;
import io.github.mightycode.mightylib.resources.texture.TextureDataLoader;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;

import static org.junit.jupiter.api.Assertions.*;

// The command svg: the tree of a loaded SVGData in text and JSON, the states it cannot show
@ExtendWith(BareEngineExtension.class)
class SVGGenComTest {
    @TempDir
    Path folder;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        WorkersTestAccess.ensureThreads(2);
    }

    private void copy(String testFile, String name) throws IOException {
        Path target = folder.resolve(name + ".svg");
        Files.copy(TestFiles.path("svg/" + testFile + ".svg"), target, StandardCopyOption.REPLACE_EXISTING);
    }

    private Resources loaded() throws InterruptedException {
        Resources resources = new Resources(new Resources.AllResourcesMethod(), 2,
                ResourceSources.of(new FolderSource(folder)), List.of(new SVGDataLoader()));
        PrintStream previous = System.err;
        System.setErr(new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));
        try {
            resources.init();
            resources.load();
            long end = System.currentTimeMillis() + 10_000;
            while (!resources.finishedCurrentLoading() && System.currentTimeMillis() < end) {
                resources.process(2);
                MainThreadTestAccess.processAll();
                Thread.sleep(1);
            }
            MainThreadTestAccess.processAll();
        } finally {
            System.setErr(previous);
        }
        return resources;
    }

    private static CommandResult execute(Resources resources, String line) {
        Commands commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new SVGGenCom(() -> resources), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
        return commands.execute(line);
    }

    private static CommandResult execute(Resources resources, SVGGeometryCache cache, String line) {
        Commands commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new SVGGenCom(() -> resources, () -> cache),
                CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
        return commands.execute(line);
    }

    private static CommandResult execute(Resources resources, SVGTextureCache textures, String line) {
        Commands commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new SVGGenCom(() -> resources, () -> null, () -> textures, () -> Runnable::run),
                CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
        return commands.execute(line);
    }

    // svg atlas: the counters and a line per image in text and in the data; without atlas (no OpenGL) said so, and
    // no page to dump
    @Test
    void atlasOfTheTextures() throws Exception {
        copy("icon", "badge");
        Resources resources = loaded();
        SVGData data = resources.getResource(SVGData.class, "badge");
        SVGTextureCache textures = new SVGTextureCache(new SVGGeometryCache(Runnable::run, Runnable::run));
        textures.shared(new SVGTextureImage.Key().set(data, data.document(), 32, 46, 0, false, true, false));
        textures.newOwn(new SVGTextureImage.Key().set(data, data.document(), 16, 16, 0, false, true, false));

        CommandResult result = execute(resources, textures, "svg atlas");
        assertTrue(result.isSuccess(), result.getMessage());
        String[] lines = result.getMessage().split("\n");
        assertTrue(lines[0].startsWith("SVG textures: 0 pages, 1 shared images (0 of handles), 1 of their own,"
                + " 0.0 MiB of 64.0 MiB"), lines[0]);
        assertEquals("No atlas: nothing is made without OpenGL", lines[1]);
        assertEquals("shared badge, 32 x 46, not made", lines[2]);
        assertEquals("own badge, 16 x 16, not made", lines[3]);
        JSONObject json = result.getData();
        assertEquals(1, json.getInt("sharedImages"));
        assertEquals(1, json.getInt("ownImages"));
        assertEquals(SVGTextureCache.DEFAULT_BUDGET, json.getLong("budget"));
        assertEquals(2, json.getJSONArray("images").length());
        JSONObject image = json.getJSONArray("images").getJSONObject(0);
        assertEquals(46, image.getInt("height"));
        assertFalse(image.getBoolean("ready"));
        assertEquals(-1, image.getInt("page"));

        CommandResult dump = execute(resources, textures, "svg atlas dump 0");
        assertFalse(dump.isSuccess());
        assertTrue(dump.getMessage().startsWith("No SVG atlas"), dump.getMessage());
        assertFalse(execute(resources, textures, "svg atlas dump").isSuccess(), "the page is needed");
    }

    // The PNG of a page: the premultiplication undone, transparent texels kept transparent
    @Test
    void dumpUndoesThePremultiplication() throws Exception {
        ByteBuffer pixels = ByteBuffer.allocate(2 * 2 * 4);
        pixels.put(new byte[]{(byte) 128, 0, 64, (byte) 128, 0, 0, 0, 0, (byte) 255, (byte) 255, (byte) 255,
                (byte) 255, 10, 20, 30, 0});
        Path file = Files.createTempDirectory("svgAtlas").resolve("page.png");
        SVGGenCom.WritePNG(pixels, 2, file.toFile());
        BufferedImage image = ImageIO.read(file.toFile());
        assertEquals(0x80FF0080, image.getRGB(0, 0));
        assertEquals(0, image.getRGB(1, 0) >>> 24);
        assertEquals(0xFFFFFFFF, image.getRGB(0, 1));
        assertEquals(0, image.getRGB(1, 1));
    }

    // svg cache: each file and its levels of detail, the counters, the budget changed
    @Test
    void cacheOfTheGeometries() throws Exception {
        copy("icon", "badge");
        Resources resources = loaded();
        Queue<Runnable> tasks = new ArrayDeque<>();
        SVGGeometryCache cache = new SVGGeometryCache(tasks::add, tasks::add);
        SVGGeometryCache.Entry entry = cache.entry(resources.getResource(SVGData.class, "badge"));
        entry.draw(0, PathDetail.MAX_LEVEL, 1);
        entry.draw(2, PathDetail.MAX_LEVEL, 1);
        while (!tasks.isEmpty())
            tasks.remove().run();
        entry.draw(4, PathDetail.MAX_LEVEL, 1);

        CommandResult result = execute(resources, cache, "svg cache");
        assertTrue(result.isSuccess(), result.getMessage());
        String[] lines = result.getMessage().split("\n");
        assertTrue(lines[0].startsWith("SVG geometries: 1 files, 3 levels, "), lines[0]);
        assertTrue(lines[0].endsWith(" MiB of 64.0 MiB, 1 builds in progress"), lines[0]);
        assertTrue(lines[1].contains("badge") && lines[1].contains(": level 0 built (")
                && lines[1].endsWith(", level 4 building"), lines[1]);
        JSONObject json = result.getData();
        assertEquals(cache.bytes(), json.getLong("bytes"));
        assertEquals(1, json.getInt("pendingBuilds"));
        assertEquals(2, json.getLong("totalBuilds"));
        JSONObject level = json.getJSONArray("entries").getJSONObject(0).getJSONArray("levels").getJSONObject(1);
        assertEquals(2, level.getInt("level"));
        assertEquals("built", level.getString("state"));
        assertTrue(level.getInt("vertices") > 0);

        // A file whose entry has no level yet (read by a renderer, not drawn): its own line, its name kept whole
        copy("icon", "plain");
        Resources more = loaded();
        cache.entry(more.getResource(SVGData.class, "plain"));
        String[] withPlain = execute(resources, cache, "svg cache").getMessage().split("\n");
        assertEquals(3, withPlain.length);
        String plain = withPlain[1].contains("plain") ? withPlain[1] : withPlain[2];
        assertTrue(plain.endsWith("plain.svg: no level asked"), plain);

        // A budget of zero: the levels drawn during this frame are kept, the others dropped at the next frame
        CommandResult budget = execute(resources, cache, "svg cache budget 0");
        assertTrue(budget.isSuccess(), budget.getMessage());
        assertEquals(0, cache.budget());
        assertTrue(cache.bytes() > 0);
        cache.beginFrame();
        execute(resources, cache, "svg cache budget 0");
        assertEquals(0, cache.bytes());
        assertEquals(1L << 20, execute(resources, cache, "svg cache budget 1").getData().getLong("budget"));
        assertFalse(execute(resources, cache, "svg cache budget -1").isSuccess());
    }

    @Test
    void treeInTextAndJson() throws Exception {
        copy("icon", "badge");
        CommandResult result = execute(loaded(), "svg badge");
        assertTrue(result.isSuccess(), result.getMessage());
        String[] lines = result.getMessage().split("\n");
        assertEquals("SVG badge: 24 x 24, viewBox 0 0 24 24, 4 nodes, 2 paths, 0 gradients, 0 clip paths,"
                + " 0 animations", lines[0]);
        assertEquals("svg", lines[1]);
        assertEquals("  g #badge", lines[2]);
        assertEquals("    circle #dot: 6 commands, fill #3366ffff", lines[3]);
        assertEquals("    path #check: 3 commands, fill none, stroke #ffffffff 2", lines[4]);

        JSONObject tree = result.getData().getJSONObject("tree");
        assertEquals("svg", tree.getString("element"));
        JSONObject group = tree.getJSONArray("children").getJSONObject(0);
        assertEquals("badge", group.getString("id"));
        assertEquals(6, group.getJSONArray("children").getJSONObject(0).getInt("commands"));
    }

    // The animations of the file after the tree: one line each, and their timing in the data
    @Test
    void animationsAreListed() throws Exception {
        copy("animated", "loader");
        CommandResult result = execute(loaded(), "svg loader");
        assertTrue(result.isSuccess(), result.getMessage());
        String message = result.getMessage();
        assertTrue(message.split("\n")[0].endsWith(", 2 animations"), message);
        assertTrue(message.contains("\nAnimations:\n  animate #pulse opacity on circle #dot (+1 copies): begin 0s;"
                + " dur 1.2s; repeatCount indefinite"), message);
        assertTrue(message.contains("\n  transform transform rotate on g #spinner: begin pulse.begin+0.5s; dur 2s;"
                + " fill freeze"), message);
        JSONObject pulse = result.getData().getJSONArray("animations").getJSONObject(0);
        assertEquals("pulse", pulse.getString("id"));
        assertEquals("opacity", pulse.getString("attribute"));
        assertEquals(2, pulse.getInt("targets"));
        assertEquals("indefinite", pulse.getString("repeatCount"));
        assertEquals(1.2, pulse.getDouble("dur"), 1e-6);
        assertTrue(pulse.isNull("repeatDur"));
        JSONObject spin = result.getData().getJSONArray("animations").getJSONObject(1);
        assertEquals("rotate", spin.getString("transformType"));
        assertEquals("pulse.begin+0.5s", spin.getJSONArray("begins").getString(0));
        assertEquals("freeze", spin.getString("fill"));
    }

    @Test
    void depthAndSubtree() throws Exception {
        copy("icon", "badge");
        Resources resources = loaded();
        CommandResult shallow = execute(resources, "svg badge --depth 1");
        assertTrue(shallow.isSuccess(), shallow.getMessage());
        assertTrue(shallow.getMessage().endsWith("  g #badge (2 children)"), shallow.getMessage());

        CommandResult subtree = execute(resources, "svg badge --id check");
        assertTrue(subtree.isSuccess(), subtree.getMessage());
        assertTrue(subtree.getMessage().endsWith("\npath #check: 3 commands, fill none, stroke #ffffffff 2"),
                subtree.getMessage());
        assertFalse(execute(resources, "svg badge --id nothing").isSuccess());
    }

    @Test
    void leftOutFeaturesAreListed() throws Exception {
        copy("unsupported", "partial");
        CommandResult result = execute(loaded(), "svg partial");
        assertTrue(result.isSuccess(), result.getMessage());
        assertTrue(result.getMessage().contains("Left out: element <text> (x2), property filter"),
                result.getMessage());
        assertEquals(2, result.getData().getJSONObject("problems").getInt("element <text>"));
    }

    @Test
    void statesThatCannotBeShown() throws Exception {
        copy("broken", "broken");
        Resources resources = loaded();
        CommandResult failed = execute(resources, "svg broken");
        assertFalse(failed.isSuccess());
        assertTrue(failed.getMessage().contains("failed"), failed.getMessage());
        CommandResult unknown = execute(resources, "svg nothing");
        assertFalse(unknown.isSuccess());
        assertTrue(unknown.getMessage().contains("No SVGData named nothing"), unknown.getMessage());
    }

    @Test
    void withoutTheLoaderTheMessageNamesIt() {
        Resources resources = new Resources(new Resources.AllResourcesMethod(), 1,
                ResourceSources.of(new FolderSource(folder)), List.of(new TextureDataLoader()));
        CommandResult result = execute(resources, "svg badge");
        assertFalse(result.isSuccess());
        assertTrue(result.getMessage().contains("SVGDataLoader"), result.getMessage());
    }
}
