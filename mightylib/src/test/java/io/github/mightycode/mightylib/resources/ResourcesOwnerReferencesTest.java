package io.github.mightycode.mightylib.resources;

import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static io.github.mightycode.mightylib.resources.DataType.TYPE_SET_UP.MAIN_CONTEXT;
import static io.github.mightycode.mightylib.resources.DataType.TYPE_SET_UP.THREAD_CONTEXT;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Data held one by one by a named owner (reference, preload, release, releaseAll), beside the batches.
 */
class ResourcesOwnerReferencesTest extends ResourcesTestBase {
    private ResourcesGLElementsTest.FakeSink sink;

    @BeforeEach
    void setSink() {
        sink = new ResourcesGLElementsTest.FakeSink();
        resources.setGLElementSink(sink);
    }

    private void pumpUntilLoaded(FakeData data) throws InterruptedException {
        long end = System.currentTimeMillis() + PUMP_TIMEOUT_MILLISECONDS;
        while (!data.isLoaded()) {
            if (System.currentTimeMillis() > end)
                fail(data.getDataName() + " still not loaded");
            frame();
            Thread.sleep(1);
        }
        pump();
    }

    @Test
    void aReferenceLoadsTheDataUntilReleased() throws Exception {
        FakeData a = fake(THREAD_CONTEXT, "a");
        start();

        resources.reference(FakeData.class, "a", "scene");
        pump();
        assertTrue(a.isLoaded());
        assertTrue(a.references.contains("owner:scene"), a.references.toString());
        assertEquals(List.of("a"), resources.heldBy("scene", FakeData.class, true));
        assertEquals(1, sink.urgent("a"), "its GL element sent during the loading");

        resources.release(FakeData.class, "a", "scene");
        pump();
        assertFalse(a.isLoaded());
        assertTrue(resources.heldBy("scene", FakeData.class, true).isEmpty());
        sink.assertAllReleased();
        assertConsistent();
    }

    @Test
    void takingADataTwiceHoldsItOnce() throws Exception {
        FakeData a = fake(THREAD_CONTEXT, "a");
        FakeData b = fake(MAIN_CONTEXT, "b");
        start();

        resources.reference(FakeData.class, "a", "scene");
        resources.reference(FakeData.class, "a", "scene");
        resources.preload(FakeData.class, "b", "scene");
        resources.preload(FakeData.class, "b", "scene");
        pumpUntilLoaded(b);
        assertEquals(1, sink.urgent("a"));
        assertEquals(1, sink.preload("b"));

        resources.release(FakeData.class, "a", "scene");
        resources.release(FakeData.class, "b", "scene");
        pump();
        assertFalse(a.isLoaded());
        assertFalse(b.isLoaded());
        assertEquals(1, a.loads.get());
        sink.assertAllReleased();
        assertConsistent();
    }

    @Test
    void aPreloadIsNotUrgentUntilReferenced() throws Exception {
        FakeData a = fake(THREAD_CONTEXT, "a");
        start();

        resources.preload(FakeData.class, "a", "world");
        assertFalse(a.urgent, "loaded after what is wanted now");
        assertTrue(a.references.contains("preload:owner:world"), a.references.toString());
        assertEquals(1, sink.preload("a"));
        assertEquals(0, sink.urgent("a"));

        // The same owner wants it now: both are held, the data becomes urgent
        resources.reference(FakeData.class, "a", "world");
        assertTrue(a.urgent);
        assertEquals(List.of("a"), resources.heldBy("world", FakeData.class, true));
        assertEquals(List.of("a"), resources.heldBy("world", FakeData.class, false));
        pump();
        assertTrue(a.isLoaded());
        assertEquals(1, a.loads.get());

        // Release drops both
        resources.release(FakeData.class, "a", "world");
        pump();
        assertFalse(a.isLoaded());
        assertTrue(a.references.isEmpty(), a.references.toString());
        sink.assertAllReleased();
        assertConsistent();
    }

    @Test
    void aPreloadDoesNotHoldWhatIsWantedNow() throws Exception {
        FakeData[] slow = new FakeData[WORKERS + 2];
        for (int i = 0; i < slow.length; ++i) {
            slow[i] = fake(THREAD_CONTEXT, "slow" + i);
            slow[i].preloadMilliseconds = 400;
        }
        FakeData now = fake(THREAD_CONTEXT, "now");
        start();

        for (FakeData data : slow)
            resources.preload(FakeData.class, data.getDataName(), "world");
        for (int i = 0; i < 20; ++i) {
            frame();
            Thread.sleep(1);
        }
        long start = System.currentTimeMillis();
        resources.reference(FakeData.class, "now", "world");

        pump();
        assertTrue(now.isLoaded());
        assertTrue(System.currentTimeMillis() - start < 300, "the data wanted now waited for the preloads");

        for (FakeData data : slow)
            pumpUntilLoaded(data);
        resources.releaseAll("world");
        pump();
        assertConsistent();
    }

    @Test
    void releaseAllDropsEveryDataOfTheOwnerOnly() throws Exception {
        FakeData a = fake(THREAD_CONTEXT, "a");
        FakeData b = fake(THREAD_CONTEXT, "b");
        FakeData shared = fake(THREAD_CONTEXT, "shared");
        start();

        resources.reference(FakeData.class, "a", "scene");
        resources.preload(FakeData.class, "b", "scene");
        resources.reference(FakeData.class, "shared", "scene");
        resources.reference(FakeData.class, "shared", "other");
        pumpUntilLoaded(b);

        resources.releaseAll("scene");
        pump();
        assertFalse(a.isLoaded());
        assertFalse(b.isLoaded());
        assertTrue(shared.isLoaded(), "still held by the other owner");
        assertEquals(List.of("owner:other"), shared.references);

        resources.releaseAll("other");
        pump();
        assertFalse(shared.isLoaded());
        sink.assertAllReleased();
        assertConsistent();
    }

    @Test
    void anOwnerAndABatchHoldTheSameDataApart() throws Exception {
        FakeData shared = fake(THREAD_CONTEXT, "shared");
        batch("current", "shared");
        start();

        resources.loadBatch("current");
        resources.reference(FakeData.class, "shared", "scene");
        pump();
        assertEquals(1, shared.loads.get());

        resources.unloadBatch("current");
        pump();
        assertTrue(shared.isLoaded(), "still held by its owner");

        resources.reference(FakeData.class, "shared", "scene");
        resources.loadBatch("current");
        resources.release(FakeData.class, "shared", "scene");
        pump();
        assertTrue(shared.isLoaded(), "still held by the batch");

        resources.unloadBatch("current");
        pump();
        assertFalse(shared.isLoaded());
        sink.assertAllReleased();
        assertConsistent();
    }

    @Test
    void anUnknownNameIsAnErrorAndHoldsNothing() throws Exception {
        start();
        List<LogEntry> errors = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.ERROR)
                errors.add(entry);
        };
        Logger.AddListener(listener);
        try {
            resources.reference(FakeData.class, "nope", "scene");
            resources.preload(FakeData.class, "nope", "scene");
            // Releasing what is not held does nothing
            resources.release(FakeData.class, "nope", "scene");
            resources.releaseAll("nobody");
        } finally {
            Logger.RemoveListener(listener);
        }

        assertEquals(2, errors.size(), errors.toString());
        assertTrue(errors.get(0).message().contains("nope"), errors.toString());
        assertTrue(errors.get(0).message().contains("scene"), errors.toString());
        assertTrue(resources.heldBy("scene", FakeData.class, true).isEmpty());
        assertTrue(sink.references.isEmpty());
    }
}
