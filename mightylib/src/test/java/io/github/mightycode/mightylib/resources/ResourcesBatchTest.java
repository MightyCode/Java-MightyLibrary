package io.github.mightycode.mightylib.resources;

import io.github.mightycode.mightylib.resources.internal.BatchResources;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.github.mightycode.mightylib.resources.DataType.TYPE_SET_UP.MAIN_CONTEXT;
import static io.github.mightycode.mightylib.resources.DataType.TYPE_SET_UP.THREAD_CONTEXT;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Batches (load, unload, shared data, regex, reloaded descriptions), what a batch weighs and the progress of a loading.
 */
class ResourcesBatchTest extends ResourcesTestBase {
    @Test
    void loadBatchLoadsWorkerAndMainContextData() throws Exception {
        FakeData worker = fake(THREAD_CONTEXT, "worker");
        FakeData main = fake(MAIN_CONTEXT, "main");
        batch("level", "worker", "main");
        start();

        resources.loadBatch("level");
        pump();

        assertTrue(worker.isLoaded());
        assertTrue(main.isLoaded());
        assertEquals(1, worker.loads.get());
        assertEquals(1, main.loads.get());
        assertConsistent();
    }

    @Test
    void aDataReadOnAWorkerCanBeLoadedOnTheMainThread() throws Exception {
        // fake() checks the thread of the load: the one of the test
        FakeData both = fake(DataType.TYPE_SET_UP.THREAD_THEN_MAIN_CONTEXT, "both");
        FakeData main = fake(MAIN_CONTEXT, "main");
        batch("level", "both", "main");
        start();

        resources.loadBatch("level");
        pump();

        assertTrue(both.isLoaded());
        assertEquals(1, both.loads.get());
        assertNotSame(Thread.currentThread(), both.preloadThread);
        assertSame(Thread.currentThread(), main.preloadThread);
        assertConsistent();

        // Read again apart on a worker, exchanged on the main thread
        int version = both.getVersion();
        resources.reload(both);
        pump();
        assertTrue(both.getVersion() > version);
        assertConsistent();
    }

    @Test
    void unloadBatchUnloadsEverything() throws Exception {
        fake(THREAD_CONTEXT, "worker");
        fake(MAIN_CONTEXT, "main");
        batch("level", "worker", "main");
        start();

        resources.loadBatch("level");
        pump();
        resources.unloadBatch("level");
        pump();

        for (FakeData data : all) {
            assertFalse(data.isLoaded(), data.getDataName());
            assertFalse(data.isPreLoaded(), data.getDataName());
            assertEquals(1, data.unloads.get(), data.getDataName());
        }
        assertConsistent();
    }

    @Test
    void sharedDataStaysLoadedWhileAnotherBatchUsesIt() throws Exception {
        FakeData shared = fake(THREAD_CONTEXT, "shared");
        FakeData onlyA = fake(MAIN_CONTEXT, "onlyA");
        batch("a", "shared", "onlyA");
        batch("b", "shared");
        start();

        resources.loadBatch("a");
        resources.loadBatch("b");
        pump();
        resources.unloadBatch("a");
        pump();

        assertTrue(shared.isLoaded());
        assertEquals(1, shared.loads.get());
        assertFalse(onlyA.isLoaded());
        assertConsistent();
    }

    @Test
    void regexSelectsData() throws Exception {
        FakeData tile1 = fake(THREAD_CONTEXT, "tile1");
        FakeData tile2 = fake(MAIN_CONTEXT, "tile2");
        FakeData other = fake(THREAD_CONTEXT, "other");
        batchRegex("tiles", "tile[0-9]+");
        start();

        resources.loadBatch("tiles");
        pump();

        assertTrue(tile1.isLoaded());
        assertTrue(tile2.isLoaded());
        assertFalse(other.isLoaded());
        assertConsistent();
    }

    // Batch unloaded then loaded again before the unloading was processed (scene left and entered again)
    @Test
    void unloadThenLoadBeforeProcessingKeepsDataLoaded() throws Exception {
        fake(THREAD_CONTEXT, "worker");
        fake(MAIN_CONTEXT, "main");
        batch("level", "worker", "main");
        start();

        resources.loadBatch("level");
        pump();
        resources.unloadBatch("level");
        resources.loadBatch("level");
        pump();

        for (FakeData data : all)
            assertTrue(data.isLoaded(), data.getDataName());
        assertConsistent();
    }

    @Test
    void allResourcesMethodLoadsEverything() throws Exception {
        fakeLoader = new FakeLoader();
        resources = new Resources(new Resources.AllResourcesMethod(), WORKERS, LoaderTestAccess.sources(folder),
                List.of(fakeLoader));
        fake(THREAD_CONTEXT, "a");
        fake(MAIN_CONTEXT, "b");
        resources.init();

        resources.loadAllOfType(FakeData.class);
        pump();

        for (FakeData data : all)
            assertTrue(data.isLoaded(), data.getDataName());
        assertConsistent();
    }

    // The description of a loaded batch changes: the new list is loaded, and unloadBatch releases exactly it
    @Test
    void reloadedBatchAppliesItsNewList() throws Exception {
        FakeData a = fake(THREAD_CONTEXT, "a");
        FakeData b = fake(THREAD_CONTEXT, "b");
        FakeData c = fake(MAIN_CONTEXT, "c");
        batch("level", "a", "b");
        start();
        resources.loadBatch("level");
        pump();

        batch("level", "b", "c");
        resources.reloadAllOfType(BatchResources.class);
        pump();
        assertFalse(a.isLoaded());
        assertTrue(b.isLoaded());
        assertTrue(c.isLoaded());
        assertEquals(1, b.loads.get(), "kept loaded while the list changed");
        assertConsistent();

        resources.unloadBatch("level");
        pump();
        for (FakeData data : all)
            assertEquals(0, data.referenceCount(), data.getDataName());
        assertConsistent();
    }

    // A new description listing an unknown data is not applied: the batch keeps what it loaded
    @Test
    void reloadedBatchWithUnknownDataKeepsItsList() throws Exception {
        FakeData a = fake(THREAD_CONTEXT, "a");
        batch("level", "a");
        start();
        resources.loadBatch("level");
        pump();

        batch("level", "a", "unknown");
        resources.reloadAllOfType(BatchResources.class);
        pump();
        assertTrue(a.isLoaded());

        resources.unloadBatch("level");
        pump();
        assertEquals(0, a.referenceCount());
        assertConsistent();
    }

    @Test
    void batchPreviewCountsTheDataAndTheMemoryStillToLoad() throws Exception {
        fake(THREAD_CONTEXT, "a");
        fake(THREAD_CONTEXT, "b");
        batch("level", "a", "b");
        start();

        JSONObject before = resources.describeBatch("level");
        assertEquals(2, before.getInt("listed"));
        assertEquals(0, before.getInt("loaded"));
        assertFalse(before.getBoolean("dependenciesKnown"));

        resources.loadBatch("level");
        pump();

        JSONObject after = resources.describeBatch("level");
        assertEquals(2, after.getInt("loaded"));
        assertTrue(after.getBoolean("dependenciesKnown"));
        assertEquals(0, after.getLong("cpuBytesToLoad"));
        assertTrue(resources.describeBatch("unknown").has("error"));
    }

    @Test
    void wantedProgressCountsWhatIsWantedNowAndLoaded() throws Exception {
        FakeData a = fake(THREAD_CONTEXT, "a");
        FakeData b = fake(THREAD_CONTEXT, "b");
        fake(THREAD_CONTEXT, "next");
        batch("level", "a", "b");
        batch("later", "next");
        start();

        int[] before = resources.wantedProgress();
        resources.loadBatch("level");
        resources.preloadBatch("later");
        int[] asked = resources.wantedProgress();
        // The preloaded data is not wanted now
        assertEquals(before[1] + 2, asked[1]);

        pump();
        int[] done = resources.wantedProgress();
        assertEquals(done[1], done[0]);
        assertEquals(before[1] + 2, done[1]);
        assertTrue(a.isLoaded() && b.isLoaded());
    }

    // Main loop until the batch is ready; what else loads may not be
    private void pumpUntilReady(String batchName) throws InterruptedException {
        long end = System.currentTimeMillis() + PUMP_TIMEOUT_MILLISECONDS;
        while (!resources.isBatchReady(batchName)) {
            if (System.currentTimeMillis() > end)
                fail(batchName + " still not ready after " + PUMP_TIMEOUT_MILLISECONDS + " ms");

            frame();
            Thread.sleep(1);
        }
    }

    @Test
    void aBatchIsReadyWhateverElseLoads() throws Exception {
        FakeData slow = fake(THREAD_CONTEXT, "slow");
        // Far longer than the test: stopped by the unload
        slow.preloadMilliseconds = 60_000;
        FakeData menu = fake(THREAD_CONTEXT, "menu"), font = fake(MAIN_CONTEXT, "font");
        menu.dependencyToAdd = font;
        batch("stream", "slow");
        batch("screen", "menu");
        start();
        assertFalse(resources.isBatchReady("screen"), "not loaded");

        resources.loadBatch("stream");
        resources.loadBatch("screen");
        assertFalse(resources.isBatchReady("screen"));
        pumpUntilReady("screen");
        assertTrue(menu.isLoaded() && font.isLoaded());
        assertFalse(resources.finishedCurrentLoading());
        assertFalse(resources.isBatchReady("stream"));

        resources.unloadBatch("stream");
        resources.unloadBatch("screen");
        pump();
        assertFalse(resources.isBatchReady("screen"));
        assertConsistent();
    }

    // The links of a data are loaded after it, the last one here by a long read
    @Test
    void aBatchIsReadyOnceItsLooseLinksAre() throws Exception {
        FakeData script = fake(THREAD_CONTEXT, "script"), module = fake(THREAD_CONTEXT, "module");
        FakeData created = fake(THREAD_CONTEXT, "created"), broken = fake(THREAD_CONTEXT, "broken");
        script.looseToAdd = new FakeData[]{module, broken};
        module.looseToAdd = new FakeData[]{created, script};
        created.preloadMilliseconds = 100;
        broken.failLoad = true;
        batch("screen", "script");
        start();

        resources.loadBatch("screen");
        pumpUntilReady("screen");
        assertTrue(script.isLoaded() && module.isLoaded() && created.isLoaded());
        assertTrue(broken.failed, "nothing more to wait for");
    }

    @Test
    void aPreloadedBatchIsNotReadyUntilItIsLoaded() throws Exception {
        FakeData room = fake(THREAD_CONTEXT, "room");
        batch("next", "room");
        start();
        resources.preloadBatch("next");
        long end = System.currentTimeMillis() + PUMP_TIMEOUT_MILLISECONDS;
        while (!room.isLoaded() && System.currentTimeMillis() < end) {
            frame();
            Thread.sleep(1);
        }
        assertTrue(room.isLoaded());
        assertFalse(resources.isBatchReady("next"), "nothing keeps it for the one that asks");

        resources.loadBatch("next");
        assertTrue(resources.isBatchReady("next"), "everything is there already");
    }
}
