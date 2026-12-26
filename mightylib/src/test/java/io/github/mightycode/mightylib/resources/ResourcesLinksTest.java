package io.github.mightycode.mightylib.resources;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static io.github.mightycode.mightylib.resources.DataType.TYPE_SET_UP.IMMEDIATELY_IN_CURRENT_CONTEXT;
import static io.github.mightycode.mightylib.resources.DataType.TYPE_SET_UP.MAIN_CONTEXT;
import static io.github.mightycode.mightylib.resources.DataType.TYPE_SET_UP.THREAD_CONTEXT;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Data that hold each other by dependencies and loose dependencies: a cycle goes with the last thing that wants it,
 * as a whole, and never while one of its members is being computed.
 */
class ResourcesLinksTest extends ResourcesTestBase {
    private static final String OWNER = "scene";

    private void hold(FakeData data) {
        resources.reference(FakeData.class, data.getDataName(), OWNER);
    }

    private void drop(FakeData data) {
        resources.release(FakeData.class, data.getDataName(), OWNER);
    }

    private static void linkLoosely(FakeData from, FakeData... to) {
        from.looseToAdd = to;
    }

    private void assertAllLoaded(boolean loaded) {
        for (FakeData data : all)
            assertEquals(loaded, data.isLoaded(), data.getDataName());
        assertConsistent();
    }

    // A script that requires a module that creates entities of the script, whichever of the two is held
    private void aMixedCycleGoesWithItsOwner(DataType.TYPE_SET_UP context, boolean holdTheDependency) throws Exception {
        FakeData script = fake(context, "script");
        FakeData module = fake(context, "module");
        script.dependencyToAdd = module;
        linkLoosely(module, script);
        start();

        FakeData held = holdTheDependency ? module : script;
        for (int i = 0; i < 2; ++i) {
            hold(held);
            pump();
            assertAllLoaded(true);

            drop(held);
            pump();
            assertAllLoaded(false);
            assertEquals(0, script.referenceCount() + module.referenceCount());
        }
    }

    @Test
    void aMixedCycleHeldByTheOneThatDependsIsUnloaded() throws Exception {
        aMixedCycleGoesWithItsOwner(THREAD_CONTEXT, false);
    }

    @Test
    void aMixedCycleHeldByTheDependencyIsUnloaded() throws Exception {
        aMixedCycleGoesWithItsOwner(MAIN_CONTEXT, true);
    }

    // The unload of each member runs inside the one of the other
    @Test
    void aMixedCycleOfImmediateDataIsUnloaded() throws Exception {
        aMixedCycleGoesWithItsOwner(IMMEDIATELY_IN_CURRENT_CONTEXT, true);
    }

    // The script requires the module, that creates "spawned", that depends on "shared" and creates the script
    @Test
    void whatACycleHoldsGoesWithItUnlessWantedOtherwise() throws Exception {
        FakeData script = fake(THREAD_CONTEXT, "script");
        FakeData module = fake(THREAD_CONTEXT, "module");
        FakeData spawned = fake(THREAD_CONTEXT, "spawned");
        FakeData shared = fake(MAIN_CONTEXT, "shared");
        script.dependencyToAdd = module;
        linkLoosely(module, spawned);
        spawned.dependencyToAdd = shared;
        linkLoosely(spawned, script);
        start();

        hold(script);
        hold(shared);
        pump();
        assertAllLoaded(true);

        // Held by two members: kept by the one that stays
        hold(spawned);
        drop(script);
        pump();
        assertAllLoaded(true);
        assertEquals(1, script.loads.get());

        drop(spawned);
        pump();
        assertFalse(script.isLoaded() || module.isLoaded() || spawned.isLoaded());
        assertTrue(shared.isLoaded(), "held by the scene");
        assertEquals(1, shared.loads.get());

        drop(shared);
        pump();
        assertAllLoaded(false);
    }

    // The module does not wait for what it creates, the script that requires the module does
    @Test
    void whatWaitsForADataWaitsForWhatItCreates() throws Exception {
        FakeData script = fake(THREAD_CONTEXT, "script");
        FakeData module = fake(THREAD_CONTEXT, "module");
        FakeData spawned = fake(THREAD_CONTEXT, "spawned");
        script.dependencyToAdd = module;
        linkLoosely(module, spawned);
        spawned.loadMilliseconds = 80;
        start();

        hold(script);
        startComputing(spawned);
        long end = System.currentTimeMillis() + PUMP_TIMEOUT_MILLISECONDS;
        while (!module.isLoaded() && System.currentTimeMillis() < end)
            frame();
        assertTrue(module.isLoaded());
        assertFalse(spawned.isLoaded(), "still computed: the module did not wait for it");
        assertFalse(script.isLoaded());

        while (!script.isLoaded() && System.currentTimeMillis() < end) {
            assertFalse(script.jobRunning && script.isPreLoaded() && !spawned.isLoaded(), "computed too early");
            frame();
        }
        assertAllLoaded(true);
    }

    // The worker computes the script with its module: the module stays until it ends
    @Test
    void aCycleDroppedWhileAMemberIsComputedWaitsForIt() throws Exception {
        FakeData script = fake(THREAD_CONTEXT, "script");
        FakeData module = fake(THREAD_CONTEXT, "module");
        script.dependencyToAdd = module;
        script.loadMilliseconds = 80;
        linkLoosely(module, script);
        start();

        hold(module);
        startComputing(script);
        drop(module);
        frame();
        assertTrue(module.isLoaded(), "used by the running step");
        pump();
        assertAllLoaded(false);
    }

    // Wanted again before the end of that step: nothing is lost, and what was put off goes on
    @Test
    void aCycleDroppedThenWantedAgainWhileAMemberIsComputedIsKept() throws Exception {
        FakeData script = fake(THREAD_CONTEXT, "script");
        FakeData module = fake(THREAD_CONTEXT, "module");
        script.dependencyToAdd = module;
        script.loadMilliseconds = 80;
        linkLoosely(module, script);
        start();

        hold(module);
        startComputing(script);
        drop(module);
        frame();
        hold(module);
        pump();
        assertAllLoaded(true);
        assertEquals(1, module.loads.get());

        drop(module);
        pump();
        assertAllLoaded(false);
    }

    private void startComputing(FakeData data) throws InterruptedException {
        long end = System.currentTimeMillis() + PUMP_TIMEOUT_MILLISECONDS;
        while (!(data.isPreLoaded() && data.jobRunning)) {
            if (System.currentTimeMillis() > end)
                fail(data.getDataName() + " never computed");
            frame();
            Thread.sleep(1);
        }
    }

    // A new version of a member leaves the cycle, another one enters it again
    @Test
    void theLinksFollowAReload() throws Exception {
        FakeData script = fake(THREAD_CONTEXT, "script");
        FakeData module = fake(THREAD_CONTEXT, "module");
        script.dependencyToAdd = module;
        linkLoosely(module, script);
        start();

        hold(script);
        pump();
        for (int i = 0; i < 4; ++i) {
            boolean linked = i % 2 != 0;
            script.dependencyToAdd = linked ? module : null;
            resources.reload(script);
            pump();
            assertTrue(script.isLoaded());
            assertEquals(linked, module.isLoaded());
        }
        resources.reload(module);
        pump();
        assertAllLoaded(true);

        drop(script);
        pump();
        assertAllLoaded(false);
    }

    // What a held data reaches by the links
    private static void reach(FakeData data, Set<DataType> reached) {
        if (!reached.add(data))
            return;
        if (data.dependencyToAdd != null)
            reach(data.dependencyToAdd, reached);
        for (FakeData loose : data.looseToAdd)
            reach(loose, reached);
    }

    private void randomGraph(int seed) throws Exception {
        all.clear();
        setUp();
        Random random = new Random(seed);
        DataType.TYPE_SET_UP[] contexts = DataType.TYPE_SET_UP.values();

        FakeData[] data = new FakeData[10];
        for (int i = 0; i < data.length; ++i) {
            data[i] = new FakeData(contexts[random.nextInt(contexts.length)], "data" + i);
            fakeLoader.add(data[i]);
            all.add(data[i]);
            if (data[i].getTypeSetUp() == THREAD_CONTEXT) {
                data[i].preloadMilliseconds = random.nextInt(4);
                data[i].loadMilliseconds = random.nextInt(4);
            }
        }
        for (int i = 0; i < data.length; ++i) {
            // Dependencies without cycle, loose ones to anywhere
            if (i > 0 && random.nextBoolean())
                data[i].dependencyToAdd = data[random.nextInt(i)];
            FakeData[] loose = new FakeData[random.nextInt(3)];
            for (int j = 0; j < loose.length; ++j)
                loose[j] = data[random.nextInt(data.length)];
            linkLoosely(data[i], loose);
        }
        start();

        Set<FakeData> held = new HashSet<>();
        for (int step = 0; step < 160; ++step) {
            FakeData one = data[random.nextInt(data.length)];
            if (random.nextInt(6) == 0) {
                resources.reload(one);
            } else if (held.remove(one)) {
                drop(one);
            } else if (held.size() < 3) {
                held.add(one);
                hold(one);
            }
            for (int f = random.nextInt(4); f > 0; --f)
                frame();

            if (step % 20 == 19) {
                pump();
                Set<DataType> reached = new HashSet<>();
                for (FakeData from : held)
                    reach(from, reached);
                for (FakeData each : data)
                    assertEquals(reached.contains(each), each.isLoaded(), "seed " + seed + ", " + each.getDataName());
                assertConsistent();
            }
        }
    }

    @Test
    void randomGraphsKeepWhatIsReachedAndNothingElse() throws Exception {
        for (int seed = 1; seed <= 25; ++seed)
            randomGraph(seed);
    }
}
