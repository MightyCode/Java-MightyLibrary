package io.github.mightycode.mightylib.resources.texture;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.WorkersTestAccess;
import io.github.mightycode.mightylib.resources.LoaderTestAccess;
import io.github.mightycode.mightylib.resources.Resources;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The atlases as resources: read from their file, unloaded, read again
@ExtendWith(BareEngineExtension.class)
class TextureDataAtlasTest {
    private static final long TIMEOUT_MILLISECONDS = 10_000;
    // More than half of the width of an atlas: one per row
    private static final int WIDTH = 600, HEIGHT = 8;

    @TempDir
    Path folder;

    private Resources resources;

    @BeforeEach
    void setUp() throws IOException {
        MainThreadTestAccess.setCurrentAsMain();
        WorkersTestAccess.ensureThreads(1);
        for (String name : List.of("first", "second"))
            ImageIO.write(new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB), "png",
                    folder.resolve(name + ".png").toFile());
        Files.writeString(folder.resolve("walls.atlas"), "first\nsecond\n");
        Files.createDirectories(folder.resolve("textures"));
        Files.writeString(folder.resolve("textures/textures.json"), "{}");

        resources = new Resources(new Resources.AllResourcesMethod(), 1, LoaderTestAccess.sources(folder),
                List.of(new TextureDataLoader(), new TextureDataAtlasLoader()));
        resources.init();
        for (String name : List.of("first", "second"))
            resources.addResourceAndSetUp(TextureData.class, new TextureData(name, name + ".png"));
    }

    private void pump() throws InterruptedException {
        long end = System.currentTimeMillis() + TIMEOUT_MILLISECONDS;
        while (!resources.finishedCurrentLoading()) {
            assertTrue(System.currentTimeMillis() < end, "still loading");
            resources.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        }
    }

    // The textures of the first read are not placed a second time
    @Test
    void anAtlasReadAgainAfterAnUnloadHasTheSameSize() throws InterruptedException {
        TextureDataAtlas walls = resources.getResource(TextureDataAtlas.class, "walls");
        for (int i = 0; i < 2; ++i) {
            resources.reference(TextureDataAtlas.class, "walls", "scene");
            pump();
            assertTrue(walls.isLoaded());
            assertEquals(2 * HEIGHT, walls.getHeight());
            assertNotNull(walls.getTexturePosition("second"));

            resources.release(TextureDataAtlas.class, "walls", "scene");
            pump();
            assertFalse(walls.isLoaded());
            assertNull(walls.getTexturePosition("second"));
        }
    }
}
