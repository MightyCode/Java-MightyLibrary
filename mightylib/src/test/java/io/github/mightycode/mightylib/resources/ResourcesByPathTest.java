package io.github.mightycode.mightylib.resources;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.data.JSONFile;
import io.github.mightycode.mightylib.resources.data.JSONLoader;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// A data found by the logical path of its file, and a reference relative to a file resolved to its data
@ExtendWith(BareEngineExtension.class)
class ResourcesByPathTest {
    @TempDir
    Path low;
    @TempDir
    Path high;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
    }

    private static void write(Path root, String path, String content) throws IOException {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private Resources create(boolean withHigh) {
        ResourceSources.Builder builder = ResourceSources.builder().add(ResourceSources.GAME_OWNER, new FolderSource(low));
        if (withHigh)
            builder.add("mod", new FolderSource(high));
        Resources resources = new Resources(new Resources.AllResourcesMethod(), 1, builder.build(),
                List.of(new JSONLoader()));
        resources.init();
        return resources;
    }

    @Test
    void foundByItsLogicalPath() throws IOException {
        write(low, "maps/a.json", "{}");
        Resources resources = create(false);

        JSONFile data = resources.getResourceByPath(JSONFile.class, "maps/a.json");
        assertNotNull(data);
        assertEquals("a", data.getDataName());
        assertSame(data, resources.getResourceByPath(JSONFile.class, "./maps\\a.json"));
        assertSame(data, resources.resolveResource(JSONFile.class, "rooms/room.json", "../maps/a.json"));
    }

    @Test
    void absentPath() throws IOException {
        write(low, "maps/a.json", "{}");
        write(low, "maps/notes.txt", "");
        Resources resources = create(false);

        assertNull(resources.getResourceByPath(JSONFile.class, "maps/b.json"));
        ResourceException missing = assertThrows(ResourceException.class,
                () -> resources.resolveResource(JSONFile.class, "rooms/room.json", "../maps/b.json"));
        assertTrue(missing.getMessage().contains("rooms/room.json"), missing.getMessage());
        assertTrue(missing.getMessage().contains("maps/b.json"), missing.getMessage());
        assertTrue(missing.getMessage().contains("not in the sources"), missing.getMessage());

        ResourceException otherType = assertThrows(ResourceException.class,
                () -> resources.resolveResource(JSONFile.class, "maps/a.json", "notes.txt"));
        assertTrue(otherType.getMessage().contains("not a JSONFile file"), otherType.getMessage());

        ResourceException outside = assertThrows(ResourceException.class,
                () -> resources.resolveResource(JSONFile.class, "maps/a.json", "../../a.json"));
        assertTrue(outside.getMessage().contains("out of the sources"), outside.getMessage());
        assertThrows(ResourceException.class, () -> resources.resolveResource(JSONFile.class, "a.json", "/a.json"));
    }

    @Test
    void twoFilesOfTheSameNameInTwoFolders() throws IOException {
        write(low, "x/same.json", "{}");
        write(low, "y/same.json", "{}");
        Resources resources = create(false);

        JSONFile kept = resources.getResource(JSONFile.class, "same");
        String keptPath = kept.path();
        String hiddenPath = keptPath.equals("x/same.json") ? "y/same.json" : "x/same.json";
        assertSame(kept, resources.getResourceByPath(JSONFile.class, keptPath));
        assertNull(resources.getResourceByPath(JSONFile.class, hiddenPath));

        ResourceException hidden = assertThrows(ResourceException.class,
                () -> resources.resolveResource(JSONFile.class, "a.json", hiddenPath));
        assertTrue(hidden.getMessage().contains("hidden by " + keptPath), hidden.getMessage());
    }

    @Test
    void higherSourceReplaces() throws IOException {
        write(low, "a.json", "{\"from\": \"low\"}");
        write(high, "a.json", "{\"from\": \"high\"}");
        write(low, "x/b.json", "{}");
        write(high, "y/b.json", "{}");
        Resources resources = create(true);

        JSONFile a = resources.getResourceByPath(JSONFile.class, "a.json");
        assertNotNull(a);
        assertEquals("{\"from\": \"high\"}", resources.sources().readString("a.json"));

        // Same name, two paths: the data of the highest source, the other file hidden
        assertSame(resources.getResource(JSONFile.class, "b"), resources.getResourceByPath(JSONFile.class, "y/b.json"));
        assertNull(resources.getResourceByPath(JSONFile.class, "x/b.json"));
    }

    @Test
    void indexFollowsTheRegistry() throws IOException {
        write(low, "a.json", "{}");
        Resources resources = create(false);
        assertNull(resources.getResourceByPath(JSONFile.class, "added.json"));

        JSONFile added = new JSONFile("added", "added.json");
        resources.addResourceAndSetUp(JSONFile.class, added);
        assertSame(added, resources.getResourceByPath(JSONFile.class, "added.json"));

        // Another data under the name of a.json, read from another file: the old path is no longer found
        JSONFile replacing = new JSONFile("a", "other/a.json");
        resources.addResourceAndSetUp(JSONFile.class, replacing);
        assertNull(resources.getResourceByPath(JSONFile.class, "a.json"));
        assertSame(replacing, resources.getResourceByPath(JSONFile.class, "other/a.json"));

        // Every way to change the registry is seen by a path already looked up in vain
        assertNull(resources.getResourceByPath(JSONFile.class, "preloaded.json"));
        JSONFile preloaded = new JSONFile("preloaded", "preloaded.json");
        resources.addPreLoadedResource(preloaded);
        assertSame(preloaded, resources.getResourceByPath(JSONFile.class, "preloaded.json"));

        assertNull(resources.getResourceByPath(JSONFile.class, "owned.json"));
        JSONFile owned = resources.addOwnedResource(JSONFile.class, new JSONFile("owned", "owned.json"), "owner");
        assertSame(owned, resources.getResourceByPath(JSONFile.class, "owned.json"));

        assertNull(resources.getResourceByPath(JSONFile.class, "created.json"));
        write(low, "created.json", "{}");
        resources.discoverNewFiles((type, data) -> true);
        assertSame(resources.getResource(JSONFile.class, "created"),
                resources.getResourceByPath(JSONFile.class, "created.json"));
        assertNotNull(resources.getResource(JSONFile.class, "created"));

        resources.deleteResource(preloaded);
        assertNull(resources.getResource(JSONFile.class, "preloaded"));
        assertNull(resources.getResourceByPath(JSONFile.class, "preloaded.json"));
    }
}
