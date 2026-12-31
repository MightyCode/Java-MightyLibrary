package io.github.mightycode.mightylib.resources;

import io.github.mightycode.mightylib.graphics.GLElementTestAccess;
import io.github.mightycode.mightylib.resources.internal.ResourcesAccess;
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

    // It fails on its own worker, maybe after the others are loaded
    private void pumpUntilFailed(FakeData data) throws InterruptedException {
        long end = System.currentTimeMillis() + PUMP_TIMEOUT_MILLISECONDS;
        while (!data.failed) {
            if (System.currentTimeMillis() > end)
                fail(data.getDataName() + " still not failed");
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

    // What a renderer asks at each draw (Text, Animation2DRenderer...)
    @Test
    void aDataDrawnThatNothingHoldsIsReportedOnce() throws Exception {
        FakeData held = fake(THREAD_CONTEXT, "held");
        FakeData forgotten = fake(THREAD_CONTEXT, "forgotten");
        FakeData failing = fake(THREAD_CONTEXT, "failing");
        failing.failLoad = true;
        start();

        List<LogEntry> entries = new CopyOnWriteArrayList<>();
        ILogListener listener = entries::add;
        Logger.AddListener(listener);
        try {
            resources.reference(FakeData.class, "held", "scene");
            assertTrue(ResourcesAccess.resources().isAwaited(held), "on its way");
            for (int i = 0; i < 2; ++i)
                assertTrue(ResourcesAccess.resources().isAwaited(forgotten));
            assertTrue(ResourcesAccess.resources().isAwaited(new FakeData(MAIN_CONTEXT, "notRegistered")));
            pump();
            assertFalse(ResourcesAccess.resources().isAwaited(held), "loaded");
        } finally {
            Logger.RemoveListener(listener);
        }

        entries.removeIf(entry -> !entry.message().contains("nothing loads it"));
        assertEquals(1, entries.size(), entries.toString());
        assertEquals(ELogLevel.WARNING, entries.get(0).level());
        assertTrue(entries.get(0).message().contains("forgotten"), entries.get(0).message());
        resources.releaseAll("scene");
        pump();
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
            slow[i].preloadMilliseconds = 1000;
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
        assertTrue(System.currentTimeMillis() - start < 900, "the data wanted now waited for the preloads");

        for (FakeData data : slow)
            pumpUntilLoaded(data);
        resources.releaseAll("world");
        pump();
        assertConsistent();
    }

    // Two owners of data that draw the same one: it stays held until the last
    @Test
    void whatTheDataDrawIsHeldByEachOwner() throws Exception {
        FakeData sprite = fake(THREAD_CONTEXT, "sprite");
        FakeData hero = fake(THREAD_CONTEXT, "hero"), thief = fake(THREAD_CONTEXT, "thief");
        hero.dependencyToAdd = sprite;
        thief.looseToAdd = new FakeData[]{sprite};
        start();

        resources.reference(FakeData.class, "hero", "scene");
        resources.preload(FakeData.class, "thief", "next");
        pumpUntilLoaded(thief);
        assertEquals(1, sink.urgent("sprite"));
        assertEquals(1, sink.preload("sprite"));

        resources.releaseAll("scene");
        pump();
        assertEquals(0, sink.urgent("sprite"));
        assertEquals(1, sink.preload("sprite"));
        assertTrue(sprite.isLoaded());

        resources.releaseAll("next");
        pump();
        sink.assertAllReleased();
        assertConsistent();
    }

    // Ready (the next room can be entered) once everything it draws is loaded and sent, or failed
    @Test
    void aHeldDataIsReadyOnceWhatItDrawsIs() throws Exception {
        FakeData room = fake(THREAD_CONTEXT, "room"), sprite = fake(THREAD_CONTEXT, "sprite");
        FakeData broken = fake(THREAD_CONTEXT, "broken");
        broken.failLoad = true;
        room.looseToAdd = new FakeData[]{sprite, broken};
        start();
        ResourcesAccess.IResourcesAccess access = ResourcesAccess.resources();
        assertFalse(access.isReady(resources, room, "scene"), "not held");

        resources.preload(FakeData.class, "room", "scene");
        assertFalse(access.isReady(resources, room, "scene"));
        pumpUntilLoaded(room);
        pumpUntilLoaded(sprite);
        pumpUntilFailed(broken);
        assertFalse(access.isReady(resources, room, "scene"), "nothing on the card yet");
        GLElementTestAccess.markLoaded(sink.elements.get("room"));
        assertFalse(access.isReady(resources, room, "scene"), "its picture is not on the card");
        GLElementTestAccess.markLoaded(sink.elements.get("sprite"));
        assertTrue(access.isReady(resources, room, "scene"));

        resources.releaseAll("scene");
        pump();
        assertFalse(access.isReady(resources, room, "scene"));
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
