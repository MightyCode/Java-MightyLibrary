package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.WorkersTestAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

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

    @Test
    void treeInTextAndJson() throws Exception {
        copy("icon", "badge");
        CommandResult result = execute(loaded(), "svg badge");
        assertTrue(result.isSuccess(), result.getMessage());
        String[] lines = result.getMessage().split("\n");
        assertEquals("SVG badge: 24 x 24, viewBox 0 0 24 24, 4 nodes, 2 paths, 0 gradients, 0 clip paths", lines[0]);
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
