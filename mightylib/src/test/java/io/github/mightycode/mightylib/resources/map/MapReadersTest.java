package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.LibraryLoaders;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.ResourceLoader;
import io.github.mightycode.mightylib.resources.ResourceReaders;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.LoaderTestAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The loaders of the maps and the tile sets give each file to the reader of its extension
@ExtendWith(BareEngineExtension.class)
class MapReadersTest {
    @TempDir
    Path folder;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
    }

    private void write(String path, String content) throws IOException {
        Path file = folder.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    @Test
    void readerOfAPluginChosenByTheExtension() throws IOException {
        write("rooms/a.fakemap", "");
        write("rooms/b.unknownmap", "");
        write("tilemap/c.tilemap", "layerSize 1 1\nlayerNumber 1 0\nlayer 0\n1\n");
        MapReadersTestAccess.FakeMapReader fake = new MapReadersTestAccess.FakeMapReader();
        TileMapLoader loader = new TileMapLoader();
        Resources resources = new Resources(new Resources.AllResourcesMethod(), 1, LoaderTestAccess.sources(folder),
                List.<ResourceLoader>of(loader),
                ResourceReaders.builder().add(fake).add(new TextTileMapReader()).build());
        resources.init();

        assertEquals(List.of("a", "c"), sorted(resources.getResourceNames(TileMap.class)),
                "a file without reader is ignored");

        TileMap a = resources.getResource(TileMap.class, "a");
        loader.initWithFile(a);
        assertEquals(List.of("rooms/a.fakemap"), fake.read);
        assertEquals(2, a.mapWidth());

        TileMap c = resources.getResource(TileMap.class, "c");
        loader.initWithFile(c);
        assertEquals(1, c.mapWidth(), "the text format of the engine is read as before");
        assertEquals(List.of("rooms/a.fakemap"), fake.read);
    }

    @Test
    void fileWithoutReaderFails() throws IOException {
        write("a.fakemap", "");
        TileMapLoader loader = LoaderTestAccess.attached(new TileMapLoader(), folder);
        ResourceException failure = assertThrows(ResourceException.class,
                () -> loader.initWithFile(new TileMap("a", "a.fakemap")));
        assertTrue(failure.getMessage().contains("a.fakemap") && failure.getMessage().contains(".tilemap"),
                failure.getMessage());
    }

    @Test
    void readersByExtension() {
        MapReadersTestAccess.FakeMapReader fake = new MapReadersTestAccess.FakeMapReader();
        ResourceReaders readers = ResourceReaders.builder().add(fake).addAll(LibraryLoaders.readers()).build();

        assertSame(fake, readers.find(TileMap.class, "maps/room.FAKEMAP"));
        assertSame(fake, readers.find(TileMap.class, "room.fakemap"));
        assertInstanceOf(TextTileMapReader.class, readers.find(TileMap.class, "room.tilemap"));
        assertInstanceOf(TextTileSetReader.class, readers.find(TileSet.class, "set.tileset"));
        assertNull(readers.find(TileSet.class, "room.fakemap"), "a reader reads one type");
        assertNull(readers.find(TileMap.class, "room.tmj"));
        assertNull(readers.find(TileMap.class, "folder.fakemap/room"));
        assertEquals(List.of(".fakemap", ".tilemap"), readers.extensions(TileMap.class));
        assertEquals(List.of(), readers.extensions(ResourceLoaderOfNothing.class));

        IllegalArgumentException twice = assertThrows(IllegalArgumentException.class,
                () -> ResourceReaders.builder().add(fake).add(new MapReadersTestAccess.FakeMapReader()));
        assertTrue(twice.getMessage().contains(".fakemap"), twice.getMessage());
        assertThrows(IllegalArgumentException.class, () -> ResourceReaders.builder().add(fake, "fakemap"));
    }

    // A type nobody reads
    abstract static class ResourceLoaderOfNothing extends io.github.mightycode.mightylib.resources.DataType {
        ResourceLoaderOfNothing() {
            super(TYPE_SET_UP.THREAD_CONTEXT, "nothing");
        }
    }

    private static List<String> sorted(List<String> names) {
        List<String> copy = new ArrayList<>(names);
        copy.sort(null);
        return copy;
    }
}
