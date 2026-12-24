package io.github.mightycode.mightylib.resources;

import io.github.mightycode.mightylib.resources.data.JSONFile;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

// When the index of the data by path is made again (one reading of the whole registry), and what it answers
class PathIndexTest {
    // A registry that counts its whole readings
    private static final class Registry extends ConcurrentHashMap<String, DataType> {
        private static final long serialVersionUID = 1L;

        private final AtomicInteger readings = new AtomicInteger();

        @Override
        public Collection<DataType> values() {
            readings.incrementAndGet();
            return super.values();
        }

        JSONFile add(String name, String path) {
            JSONFile data = new JSONFile(name, path);
            put(name, data);
            return data;
        }
    }

    // A data whose files are known once it is read, like a shader and its includes
    private static final class IncludingData extends DataType {
        private volatile List<String> files = List.of("main.txt");

        IncludingData() {
            super(TYPE_SET_UP.THREAD_CONTEXT, "including");
        }

        @Override
        public List<String> sourcePaths() {
            return files;
        }

        @Override
        protected boolean internLoad() {
            return true;
        }

        @Override
        protected void internUnload() {
            // Nothing held
        }
    }

    private final PathIndex index = new PathIndex();
    private final Registry registry = new Registry();

    private DataType find(String path) {
        return index.find(JSONFile.class, registry, path);
    }

    @Test
    void missesReadTheRegistryOnce() {
        JSONFile a = registry.add("a", "a.json");
        for (int i = 0; i < 100; ++i)
            assertNull(find("missing" + i + ".json"));
        assertSame(a, find("a.json"));
        assertEquals(1, registry.readings.get());
    }

    @Test
    void onlyAMissReadsAChangedRegistryAgain() {
        JSONFile a = registry.add("a", "a.json");
        assertSame(a, find("a.json"));

        // Textures added one by one by the models, while the maps find theirs
        for (int i = 0; i < 100; ++i) {
            registry.add("added" + i, "added" + i + ".json");
            index.registryChanged(JSONFile.class);
            assertSame(a, find("a.json"));
        }
        assertEquals(1, registry.readings.get());

        assertSame(registry.get("added7"), find("added7.json"));
        assertNull(find("missing.json"));
        assertEquals(2, registry.readings.get());
    }

    @Test
    void removedOrReplacedDataNoLongerFound() {
        registry.add("a", "a.json");
        assertNotNull(find("a.json"));

        JSONFile replacing = registry.add("a", "other/a.json");
        index.registryChanged(JSONFile.class);
        assertNull(find("a.json"));
        assertSame(replacing, find("other/a.json"));

        registry.remove("a");
        index.registryChanged(JSONFile.class);
        assertNull(find("other/a.json"));
    }

    @Test
    void filesThatChangeWithoutTheRegistry() {
        IncludingData data = new IncludingData();
        registry.put(data.getDataName(), data);
        assertNull(index.find(IncludingData.class, registry, "include.txt"));

        data.files = List.of("main.txt", "include.txt");
        assertSame(data, index.find(IncludingData.class, registry, "include.txt"));
    }

    // A data is found as soon as its registration is announced, whatever the other threads look up meanwhile
    @Test
    void foundOnceAnnouncedWithOtherThreadsLooking() throws InterruptedException {
        AtomicBoolean stop = new AtomicBoolean();
        Thread[] lookers = new Thread[3];
        for (int i = 0; i < lookers.length; ++i) {
            lookers[i] = new Thread(() -> {
                while (!stop.get())
                    find("missing.json");
            }, "path-looker-" + i);
            lookers[i].start();
        }

        try {
            for (int i = 0; i < 2000; ++i) {
                JSONFile added = registry.add("added" + i, "added" + i + ".json");
                index.registryChanged(JSONFile.class);
                assertSame(added, find("added" + i + ".json"));
            }
        } finally {
            stop.set(true);
            for (Thread looker : lookers)
                looker.join();
        }
    }
}
