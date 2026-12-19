package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.AnimationSetLoader;
import io.github.mightycode.mightylib.resources.animation.EAnimationDirection;
import io.github.mightycode.mightylib.resources.animation.FrameData;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.resources.map.TileSetAnimations;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.joml.Vector2i;
import org.joml.Vector4i;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/*
 * A tile set of Tiled read as a set of animations (tilesets/animated.tsj, 4 x 2 tiles of 16 pixels): a clip per tile,
 * named by its property clip or tile<id>, its frames those of its animation or the tile alone, repeat and direction
 * read from its properties
 */
@ExtendWith(BareEngineExtension.class)
class TiledTileSetAnimationReaderTest {
    private AnimationSetLoader animations;
    private TiledTestResources files;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        animations = new AnimationSetLoader();
        files = new TiledTestResources(List.of(animations), new TiledTileSetReader(),
                new TiledTileSetAnimationReader());
    }

    private AnimationSetData read(TiledTestResources in, AnimationSetLoader loader, String name) {
        AnimationSetData set = in.resources.getResource(AnimationSetData.class, name);
        assertNotNull(set, name);
        loader.initWithFile(set);
        return set;
    }

    private static List<String> messages(List<LogEntry> problems) {
        return problems.stream().map(LogEntry::message).collect(Collectors.toList());
    }

    @Test
    void aClipPerTile() {
        List<LogEntry> problems = TiledTestResources.problemsOf(() -> read(files, animations, "animated"));
        AnimationSetData set = files.resources.getResource(AnimationSetData.class, "animated");

        assertEquals("blocks", set.textureName(), "the texture of the tile set");
        assertEquals(List.of("switchOn", "tile1", "tile2", "tile3", "tile4", "tile5", "tile6", "tile7"),
                set.clipNames(), "in the order of the ids; a clip taken, or the name of another tile: tile<id>");
        assertSame(files.resources.getResource(TileSet.class, "animated"),
                files.resources.getResource(TileSet.class, "animated"), "the file is a tile set too");

        AnimationClip on = set.clip("switchOn");
        assertEquals(1, on.repeat());
        assertEquals(3, on.frameCount());
        FrameData third = on.frame(2);
        assertEquals(new Vector4i(2 * 16, 16, 16, 16), third.getFramePositionReference(), "tile 6: column 2, row 1");
        assertEquals(0.3f, third.duration(), 1e-6, "milliseconds to seconds");
        assertEquals(new Vector2i(0, 0), third.getOriginReference(), "the top left corner");

        AnimationClip still = set.clip("tile1");
        assertEquals(1, still.frameCount(), "a tile without animation: itself");
        assertEquals(16, still.frame(0).getFramePositionReference().x);
        assertEquals(0, still.repeat(), "loops");

        assertEquals(EAnimationDirection.PING_PONG, set.clip("tile3").direction());
        assertEquals(2, set.clip("tile3").frameCount());
        assertEquals(EAnimationDirection.REVERSE, set.clip("tile4").direction(), "backward; its own name as clip");
        assertEquals(EAnimationDirection.FORWARD, set.clip("tile6").direction());
        assertEquals(0, set.clip("tile5").repeat());
        assertEquals(0, set.clip("tile7").repeat());

        List<String> warnings = messages(problems);
        assertEquals(5, warnings.size(), warnings.toString());
        assertTrue(warnings.stream().anyMatch(message -> message.contains("animated, tile 1: the clip switchOn")),
                warnings.toString());
        assertTrue(warnings.stream().anyMatch(message -> message.contains("animated, tile 2: the clip tile5")),
                warnings.toString());
        assertTrue(warnings.stream().anyMatch(message -> message.contains("tile 5: repeat")), warnings.toString());
        assertTrue(warnings.stream().anyMatch(message -> message.contains("tile 6: unknown direction")),
                warnings.toString());
        assertTrue(warnings.stream().anyMatch(message -> message.contains("tile 7: repeat")), warnings.toString());
    }

    @Test
    void theNameOfTheClipOfATile() {
        files.tileSets.initWithFile(files.resources.getResource(TileSet.class, "animated"));
        TileSet tileSet = files.resources.getResource(TileSet.class, "animated");
        List<LogEntry> problems = TiledTestResources.problemsOf(() -> {
            assertEquals("switchOn", TileSetAnimations.clipName(tileSet, 0));
            assertEquals("tile1", TileSetAnimations.clipName(tileSet, 1), "the second switchOn");
            assertEquals("tile2", TileSetAnimations.clipName(tileSet, 2));
            assertEquals("tile4", TileSetAnimations.clipName(tileSet, 4));
            assertEquals("tile40", TileSetAnimations.clipName(tileSet, 40), "out of the tile set");
        });
        assertTrue(problems.isEmpty(), "the warnings are those of the clips only: " + problems);
    }

    @Test
    void theWarningsOfTheZonesAreThoseOfTheTileSet() {
        // blocks.tsj has rotated zones: its tile set says so (TiledTileSetReaderTest), its set of animations not again
        List<LogEntry> problems = TiledTestResources.problemsOf(() -> read(files, animations, "blocks"));
        assertTrue(problems.isEmpty(), problems.toString());
    }

    @Test
    void theNamesDoNotDependOnTheNumberOfTiles() {
        // Not counted (no texture): the names are those of the counted tile set of the same file
        TileSet tileSet = new TileSet("uncounted", "uncounted");
        tileSet.setTile(0, MapProperties.builder().string("clip", "tile40").build(), List.of());
        tileSet.setTile(3, MapProperties.builder().string("clip", "open").build(), List.of());
        tileSet.setTile(5, MapProperties.builder().string("clip", "open").build(), List.of());
        assertEquals("tile0", TileSetAnimations.clipName(tileSet, 0),
                "tile40 is the name of another tile, out of the set");
        assertEquals("tile1", TileSetAnimations.clipName(tileSet, 1));
        assertEquals("open", TileSetAnimations.clipName(tileSet, 3));
        assertEquals("tile5", TileSetAnimations.clipName(tileSet, 5), "the second open");
    }

    @Test
    void aTileSetWithoutDescribedTile() {
        AnimationSetData set = read(files, animations, "icons");
        assertEquals("tile0", set.clipNames().get(0));
        assertTrue(set.clipCount() > 0);
        for (String name : set.clipNames())
            assertEquals(1, set.clip(name).frameCount(), name);
    }

    @Test
    void readAgainWithItsFile(@TempDir Path root) throws IOException {
        Path source = TestFiles.path("tiled");
        for (String file : List.of("tilesets/animated.tsj", "textures/textures.json", "textures/tilesets/blocks.png")) {
            Files.createDirectories(root.resolve(file).getParent());
            Files.copy(source.resolve(file), root.resolve(file));
        }
        AnimationSetLoader loader = new AnimationSetLoader();
        TiledTestResources copy = new TiledTestResources(root, List.of(loader), new TiledTileSetReader(),
                new TiledTileSetAnimationReader());
        AnimationSetData set = read(copy, loader, "animated");
        assertEquals("switchOn", set.clipNames().get(0));

        Path file = root.resolve("tilesets/animated.tsj");
        Files.writeString(file, Files.readString(file, StandardCharsets.UTF_8).replace("switchOn", "lever"),
                StandardCharsets.UTF_8);
        AnimationSetData again = new AnimationSetData("animated", set.path());
        again.attachTo(copy.resources);
        loader.initWithFile(again);
        assertEquals("lever", again.clipNames().get(0), "the file read again: its new clips");
        assertEquals("tile1", again.clipNames().get(1), "the second lever");
    }
}
