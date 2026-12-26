package io.github.mightycode.mightylib.resources;

import io.github.mightycode.mightylib.graphics.GLElement;
import io.github.mightycode.mightylib.graphics.GLElementTestAccess;
import io.github.mightycode.mightylib.graphics.shader.FallbackShader;
import io.github.mightycode.mightylib.graphics.shader.FallbackShaderData;
import io.github.mightycode.mightylib.graphics.shader.Shader;
import io.github.mightycode.mightylib.graphics.shader.ShaderData;
import io.github.mightycode.mightylib.resources.internal.BatchResources;
import io.github.mightycode.mightylib.resources.internal.IGLElementSink;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.github.mightycode.mightylib.resources.DataType.TYPE_SET_UP.THREAD_CONTEXT;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The GL elements held by the batches: one reference per load for each data listed and what it draws (urgent for a
 * loaded batch, not for a preloaded one), none for "gpu": false or a dependency that is not drawn, all given back by
 * unload, cancelPreload or a new description. What the types of the library draw: DrawnDependenciesTest.
 */
class ResourcesGLElementsTest extends ResourcesTestBase {
    // Counts the references by data name, like GLResources would
    static class FakeSink implements IGLElementSink {
        final Map<String, int[]> references = new HashMap<>();
        final Map<String, GLElement> elements = new HashMap<>();
        // How many times each was taken, given back since or not
        final Map<String, Integer> acquired = new HashMap<>();

        @Override
        public GLElement acquire(DataType data, boolean urgent) {
            int[] counts = references.computeIfAbsent(data.getDataName(), name -> new int[2]);
            ++counts[urgent ? 0 : 1];
            acquired.merge(data.getDataName(), 1, Integer::sum);
            return elements.computeIfAbsent(data.getDataName(), name -> GLElementTestAccess.named(new GLElement() {
                @Override
                public boolean load(int remainingMilliseconds) {
                    return true;
                }

                @Override
                public void unload(int remainingMilliseconds) {}
            }, name));
        }

        // Names of the data given to dataReloaded, in order
        final List<String> reloadedData = new ArrayList<>();

        @Override
        public void dataReloaded(DataType data) {
            reloadedData.add(data.getDataName());
        }

        @Override
        public void release(GLElement element, boolean urgent) {
            int[] counts = references.get(element.getName());
            --counts[urgent ? 0 : 1];
            assertTrue(counts[0] >= 0 && counts[1] >= 0, "released more than acquired: " + element.getName());
        }

        int urgent(String name) {
            int[] counts = references.get(name);
            return counts == null ? 0 : counts[0];
        }

        int preload(String name) {
            int[] counts = references.get(name);
            return counts == null ? 0 : counts[1];
        }

        void assertAllReleased() {
            for (Map.Entry<String, int[]> entry : references.entrySet()) {
                assertEquals(0, entry.getValue()[0], entry.getKey());
                assertEquals(0, entry.getValue()[1], entry.getKey());
            }
        }
    }

    private FakeSink sink;

    @BeforeEach
    void setSink() {
        sink = new FakeSink();
        resources.setGLElementSink(sink);
    }

    private void batchWithoutGPU(String name, String sent, String notSent) throws IOException {
        String content = "{\"batchs\":["
                + "{\"type\":\"Fake\",\"files\":[\"" + sent + "\"],\"regex\":[]},"
                + "{\"type\":\"Fake\",\"files\":[\"" + notSent + "\"],\"regex\":[],\"gpu\":false}]}";
        Files.write(folder.resolve("batchs").resolve(name + ".batch"), content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void loadedBatchHoldsUrgentElementsUntilUnloaded() throws Exception {
        fake(THREAD_CONTEXT, "a");
        fake(THREAD_CONTEXT, "b");
        batch("level", "a", "b");
        start();

        resources.loadBatch("level");
        pump();
        assertEquals(1, sink.urgent("a"));
        assertEquals(1, sink.urgent("b"));
        assertEquals(0, sink.preload("a"));

        resources.unloadBatch("level");
        pump();
        sink.assertAllReleased();
    }

    // The program of a shader is the GL element of its sources, the fallback ones give the fallback program
    @Test
    void shaderDataGivesItsProgram() {
        ShaderData data = new ShaderData("program", true, "v.glsl", "f.glsl");
        assertEquals(Shader.class, data.glElementType());
        Shader program = (Shader) data.createGLElement();
        assertSame(data, program.getData());
        assertTrue(program.isDimension2DShader());

        FallbackShaderData fallback = new FallbackShaderData();
        assertEquals(Shader.class, fallback.glElementType());
        assertInstanceOf(FallbackShader.class, fallback.createGLElement());
        assertFalse(fallback.hasSource());
    }

    // A reload that failed on a missing include: the included file is watched too, creating it reloads the shader
    @Test
    void aShaderWatchesTheFilesOfAFailedReload() {
        ShaderData data = new ShaderData("program", true, "v.glsl", "f.glsl");
        ShaderData copy = new ShaderData("program", true, "v.glsl", "f.glsl");
        copy.setSourcePaths(List.of("v.glsl", "missing.glsl"));

        ((DataType) data).reloadFailed(copy);
        assertEquals(List.of("v.glsl", "f.glsl", "missing.glsl"), data.sourcePaths());
    }

    // The sink tries again the elements that failed with the previous version: told of each reload, not of a first load
    @Test
    void theSinkIsToldWhenADataIsReloaded() throws Exception {
        FakeData apart = fake(THREAD_CONTEXT, "apart");
        FakeData inPlace = fake(THREAD_CONTEXT, "inPlace");
        inPlace.reloadApart = false;
        batch("level", "apart", "inPlace");
        start();

        resources.loadBatch("level");
        pump();
        assertTrue(sink.reloadedData.isEmpty());

        resources.reload(apart);
        resources.reload(inPlace);
        pump();
        assertTrue(sink.reloadedData.contains("apart"));
        assertTrue(sink.reloadedData.contains("inPlace"));
        assertEquals(2, sink.reloadedData.size());
        assertConsistent();
    }

    @Test
    void whatADataDrawsIsSentWithIt() throws Exception {
        FakeData sent = fake(THREAD_CONTEXT, "sent");
        fake(THREAD_CONTEXT, "cpuOnly").dependencyToAdd = fake(THREAD_CONTEXT, "drawnByNone");
        FakeData drawn = fake(THREAD_CONTEXT, "drawn"), atlasPicture = fake(THREAD_CONTEXT, "atlasPicture");
        sent.dependencyToAdd = drawn;
        // Loose links make cycles
        drawn.looseToAdd = new FakeData[]{sent, atlasPicture, fake(THREAD_CONTEXT, "deeper")};
        drawn.notDrawn = atlasPicture;
        batchWithoutGPU("level", "sent", "cpuOnly");
        start();

        resources.loadBatch("level");
        pump();
        assertEquals(1, sink.urgent("sent"));
        assertEquals(1, sink.urgent("drawn"));
        assertEquals(1, sink.urgent("deeper"));
        for (String notSent : new String[]{"cpuOnly", "drawnByNone", "atlasPicture"})
            assertFalse(sink.references.containsKey(notSent), notSent);

        resources.unloadBatch("level");
        pump();
        sink.assertAllReleased();
        for (FakeData data : all)
            assertTrue(data.glElementHolds.isEmpty(), data.getDataName());
        assertConsistent();
    }

    // Two loads of the batch, each with its references; listed and drawn by another: held once by load
    @Test
    void eachLoadHoldsAnElementOnce() throws Exception {
        FakeData sprite = fake(THREAD_CONTEXT, "sprite");
        fake(THREAD_CONTEXT, "first").dependencyToAdd = sprite;
        fake(THREAD_CONTEXT, "second").dependencyToAdd = sprite;
        batch("level", "first", "second", "sprite");
        start();

        resources.loadBatch("level");
        resources.loadBatch("level");
        pump();
        assertEquals(2, sink.urgent("sprite"));

        resources.unloadBatch("level");
        pump();
        assertEquals(1, sink.urgent("sprite"));
        resources.unloadBatch("level");
        pump();
        sink.assertAllReleased();
        assertConsistent();
    }

    // Read again, the data draws another one: taken before the previous is given back, what is still drawn untouched
    @Test
    void aReloadFollowsWhatTheDataDrawsNow() throws Exception {
        for (boolean apart : new boolean[]{true, false}) {
            String way = apart ? "apart" : "inPlace";
            FakeData sprite = fake(THREAD_CONTEXT, way), before = fake(THREAD_CONTEXT, way + "Before"),
                    after = fake(THREAD_CONTEXT, way + "After"), kept = fake(THREAD_CONTEXT, way + "Kept");
            sprite.reloadApart = apart;
            sprite.dependencyToAdd = before;
            sprite.looseToAdd = new FakeData[]{kept};
        }
        batch("level", "apart", "inPlace");
        start();
        resources.loadBatch("level");
        pump();

        for (FakeData data : new ArrayList<>(all)) {
            if (data.dependencyToAdd == null)
                continue;
            String way = data.getDataName();
            assertEquals(1, sink.urgent(way + "Before"));
            data.dependencyToAdd = (FakeData) resources.getResource(FakeData.class, way + "After");
            resources.reload(data);
            pump();
            assertEquals(0, sink.urgent(way + "Before"), way);
            assertEquals(1, sink.urgent(way + "After"), way);
            assertEquals(1, sink.urgent(way + "Kept"), way);
            // Read again in place, the data is emptied: what it draws leaves with it, then comes back
            if (data.reloadApart)
                assertEquals(1, sink.acquired.get(way + "Kept"), "never given back meanwhile");
            assertEquals(1, sink.urgent(way), way);
        }

        resources.unloadBatch("level");
        pump();
        sink.assertAllReleased();
        assertConsistent();
    }

    // What a failed data would have drawn is no longer held: a loading screen does not wait for it
    @Test
    void aFailedDataNoLongerHoldsWhatItDraws() throws Exception {
        FakeData failing = fake(THREAD_CONTEXT, "failing");
        failing.dependencyToAdd = fake(THREAD_CONTEXT, "picture");
        failing.failLoad = true;
        batch("level", "failing");
        start();

        loadCapturingErrors("level");
        assertTrue(failing.failed);
        assertEquals(1, sink.urgent("failing"));
        assertEquals(1, sink.acquired.get("picture"));
        assertEquals(0, sink.urgent("picture"));

        // Fixed: read again, it holds it again
        failing.failLoad = false;
        resources.reload(failing);
        pump();
        assertEquals(1, sink.urgent("picture"));

        resources.unloadBatch("level");
        pump();
        sink.assertAllReleased();
        assertConsistent();
    }

    // Given back before the data was read: what it draws was never known, nor taken by the read that ends later
    @Test
    void aPreloadCancelledDuringTheReadHoldsNothing() throws Exception {
        FakeData slow = fake(THREAD_CONTEXT, "slow");
        slow.dependencyToAdd = fake(THREAD_CONTEXT, "picture");
        slow.preloadMilliseconds = 50;
        batch("next", "slow");
        start();

        resources.preloadBatch("next");
        frame();
        assertEquals(1, sink.preload("slow"));
        resources.cancelPreloadBatch("next");
        pump();
        sink.assertAllReleased();
        assertFalse(sink.references.containsKey("picture"));
        assertConsistent();
    }

    @Test
    void preloadedBatchHoldsElementsWithoutUrgency() throws Exception {
        fake(THREAD_CONTEXT, "a");
        batch("next", "a");
        start();

        resources.preloadBatch("next");
        pump();
        assertEquals(0, sink.urgent("a"));
        assertEquals(1, sink.preload("a"));

        // Entering the scene: loaded for real, then the preload is canceled (SceneManager.changeScene)
        resources.loadBatch("next");
        resources.cancelPreloadBatch("next");
        pump();
        assertEquals(1, sink.urgent("a"));
        assertEquals(0, sink.preload("a"));

        resources.unloadBatch("next");
        pump();
        sink.assertAllReleased();
    }

    @Test
    void newDescriptionAcquiresAddedAndReleasesRemoved() throws Exception {
        fake(THREAD_CONTEXT, "a");
        fake(THREAD_CONTEXT, "b");
        fake(THREAD_CONTEXT, "c");
        batch("level", "a", "b");
        start();
        resources.loadBatch("level");
        pump();

        batch("level", "b", "c");
        resources.reloadAllOfType(BatchResources.class);
        pump();
        assertEquals(0, sink.urgent("a"));
        assertEquals(1, sink.urgent("b"));
        assertEquals(1, sink.urgent("c"));

        resources.unloadBatch("level");
        pump();
        sink.assertAllReleased();
    }

    @Test
    void withoutSinkNothingIsSent() throws Exception {
        resources.setGLElementSink(null);
        FakeData a = fake(THREAD_CONTEXT, "a");
        batch("level", "a");
        start();

        resources.loadBatch("level");
        pump();
        assertTrue(a.isLoaded());
        assertTrue(sink.references.isEmpty());

        resources.unloadBatch("level");
        pump();
        assertConsistent();
    }

    @Test
    void aBatchIsReadyOnceWhatItDrawsIsOnTheCard() throws Exception {
        FakeData menu = fake(THREAD_CONTEXT, "menu"), icon = fake(THREAD_CONTEXT, "icon");
        FakeData other = fake(THREAD_CONTEXT, "other");
        menu.dependencyToAdd = icon;
        batch("screen", "menu");
        batch("scene", "other");
        start();
        resources.loadBatch("scene");
        resources.loadBatch("screen");
        pump();
        assertTrue(other.isLoaded());
        assertFalse(resources.isBatchReady("screen"));
        GLElementTestAccess.markLoaded(sink.elements.get("menu"));
        assertFalse(resources.isBatchReady("screen"), "its picture is not on the card");
        GLElementTestAccess.markLoaded(sink.elements.get("icon"));
        assertTrue(resources.isBatchReady("screen"));
        assertFalse(resources.isBatchReady("scene"));
    }
}
