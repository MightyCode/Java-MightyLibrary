package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.WorkersTestAccess;
import io.github.mightycode.mightylib.resources.LibraryLoaders;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// SVGData read by its loader from the files of a folder: loading, WARNING of the unsupported, fallback, hot reload
@ExtendWith(BareEngineExtension.class)
class SVGDataLoaderTest {
    private static final long TIMEOUT_MILLISECONDS = 10_000;

    @TempDir
    Path folder;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        WorkersTestAccess.ensureThreads(2);
    }

    private void copy(String testFile, String name) throws IOException {
        Path target = folder.resolve("icons").resolve(name + ".svg");
        Files.createDirectories(target.getParent());
        Files.copy(TestFiles.path("svg/" + testFile + ".svg"), target,
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    private Resources resources(boolean strict) {
        Resources resources = new Resources(new Resources.AllResourcesMethod(), 2,
                ResourceSources.of(new FolderSource(folder)), List.of(new SVGDataLoader()));
        resources.setStrict(strict);
        return resources;
    }

    // Runs the code, returns what was written on System.err meanwhile
    private static String errors(Runnable code) {
        PrintStream previous = System.err;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setErr(new PrintStream(captured, true, StandardCharsets.UTF_8));
        try {
            code.run();
        } finally {
            System.setErr(previous);
        }
        return captured.toString(StandardCharsets.UTF_8);
    }

    private static void pump(Resources resources) throws InterruptedException {
        long end = System.currentTimeMillis() + TIMEOUT_MILLISECONDS;
        while (!resources.finishedCurrentLoading()) {
            if (System.currentTimeMillis() > end)
                fail("Resources still loading");
            resources.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        }
        MainThreadTestAccess.processAll();
    }

    private static int occurrences(String text, String part) {
        int count = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + 1))
            count++;
        return count;
    }

    @Test
    void filesAreLoadedByName() throws Exception {
        copy("icon", "badge");
        Resources resources = resources(false);
        String errors = errors(() -> {
            resources.init();
            resources.load();
        });
        pump(resources);
        SVGData badge = resources.getResource(SVGData.class, "badge");
        assertNotNull(badge);
        assertTrue(badge.isLoaded());
        assertEquals("icons/badge.svg", badge.path());
        SVGDocument document = badge.document();
        assertEquals(24, document.width());
        assertNotNull(document.find("check"));
        assertTrue(badge.estimatedCpuBytes() > 0);
        assertFalse(errors.contains("badge"), errors);
    }

    @Test
    void unsupportedFeaturesGiveOneWarning() throws Exception {
        copy("unsupported", "partial");
        Resources resources = resources(false);
        String errors = errors(() -> {
            resources.init();
            resources.load();
            try {
                pump(resources);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        SVGData partial = resources.getResource(SVGData.class, "partial");
        assertTrue(partial.isLoaded());
        assertNotNull(partial.document().find("box"));
        assertEquals(1, occurrences(errors, "SVG file icons/partial.svg"), errors);
        assertTrue(errors.contains("element <text> (x2)"), errors);
        assertTrue(errors.contains("property filter"), errors);
    }

    @Test
    void malformedFileFailsAndTheFallbackIsUsed() throws Exception {
        copy("broken", "broken");
        Resources resources = resources(false);
        String errors = errors(() -> {
            resources.init();
            resources.load();
            try {
                pump(resources);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        SVGData broken = resources.getResource(SVGData.class, "broken");
        assertTrue(broken.hasFailed());
        assertTrue(errors.contains("broken.svg"), errors);
        SVGData usable = resources.usable(SVGData.class, broken);
        assertEquals(Resources.FALLBACK_NAME, usable.getDataName());
        assertTrue(usable.isLoaded());
        SVGDocument fallback = usable.document();
        assertEquals(FallbackSVG.SIZE, fallback.width());
        assertEquals(2, fallback.pathCount());
        assertTrue(fallback.problems().isEmpty());
        assertSame(usable, resources.getFallback(SVGData.class));
    }

    @Test
    void strictResourcesRefuseAMalformedFile() throws Exception {
        copy("broken", "broken");
        Resources resources = resources(true);
        assertThrows(IllegalStateException.class, () -> errors(() -> {
            resources.init();
            resources.load();
            try {
                pump(resources);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));
    }

    @Test
    void reloadSwapsTheDocumentAndKeepsItOnFailure() throws Exception {
        copy("icon", "badge");
        Resources resources = resources(false);
        errors(() -> {
            resources.init();
            resources.load();
        });
        pump(resources);
        SVGData badge = resources.getResource(SVGData.class, "badge");
        SVGDocument first = badge.document();
        int version = badge.getVersion();

        copy("unsupported", "badge");
        errors(() -> resources.reload(badge));
        pump(resources);
        assertNotSame(first, badge.document());
        assertNotNull(badge.document().find("box"));
        assertEquals(version + 1, badge.getVersion());

        // A broken version: the previous document stays
        SVGDocument second = badge.document();
        copy("broken", "badge");
        String errors = errors(() -> {
            resources.reload(badge);
            try {
                pump(resources);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        assertSame(second, badge.document());
        assertEquals(version + 1, badge.getVersion());
        assertFalse(badge.hasFailed());
        assertTrue(errors.contains("badge.svg"), errors);
    }

    @Test
    void aCancelledPreloadDropsTheTreeRead() {
        SVGData data = new SVGData("badge", "icons/badge.svg");
        data.setDocument(SVGReader.read("<svg xmlns='http://www.w3.org/2000/svg' width='4' height='4'/>"));
        data.internCancelPreload();
        assertNull(data.document());

        // The fallback keeps its generated document
        SVGData fallback = SVGData.fallback();
        assertTrue(fallback.internLoad());
        fallback.internCancelPreload();
        assertNotNull(fallback.document());
    }

    @Test
    void theLoaderIsInTheOptionalLoaders() {
        assertTrue(LibraryLoaders.all().stream().anyMatch(loader -> loader instanceof SVGDataLoader));
        assertNull(new SVGDataLoader().filterFile("icons/a.png"));
        assertEquals("a", new SVGDataLoader().filterFile("icons/a.svg"));
    }
}
