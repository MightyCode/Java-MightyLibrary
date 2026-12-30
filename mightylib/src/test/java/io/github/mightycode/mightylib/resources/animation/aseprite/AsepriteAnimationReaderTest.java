package io.github.mightycode.mightylib.resources.animation.aseprite;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.LoaderTestAccess;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.ResourceReaders;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.AnimationSetLoader;
import io.github.mightycode.mightylib.resources.animation.AnimationSetReader;
import io.github.mightycode.mightylib.resources.animation.EAnimationDirection;
import io.github.mightycode.mightylib.resources.animation.FrameData;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TextTileMapReader;
import io.github.mightycode.mightylib.resources.texture.TextureDataLoader;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2i;
import org.joml.Vector4i;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// The exports of Aseprite (src/test/resources/aseprite, written for the project in the JSON of an export of
// Aseprite 1.3 with --format json-array --list-tags --list-slices --list-layers, and one made by Aseprite itself):
// frames, tags, slices, events, variants of the fields, frames out of every tag, broken files
@ExtendWith(BareEngineExtension.class)
class AsepriteAnimationReaderTest {
    private Resources resources;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        resources = new Resources(new Resources.AllResourcesMethod(), 1,
                LoaderTestAccess.sources(TestFiles.path("aseprite")),
                List.of(new TextureDataLoader(), new AnimationSetLoader()));
        resources.init();
    }

    private AnimationSetData read(String name, String path) {
        AnimationSetData set = new AnimationSetData(name, path);
        new AsepriteAnimationReader().read(set, resources);
        return set;
    }

    private AnimationSetData knight() {
        return read("knight", "animations/knight.aseprite.json");
    }

    @Test
    void theTagsAreTheClipsInTheirOrder() {
        AnimationSetData set = knight();

        assertEquals("knight", set.textureName(), "meta.image relative to the file");
        assertEquals(List.of("idle", "walk", "attack", "spin"), set.clipNames());
        AnimationClip idle = set.clip("idle");
        assertEquals(EAnimationDirection.FORWARD, idle.direction());
        assertTrue(idle.isLooping(), "no repeat: a loop");
        assertEquals(2, idle.frameCount());
        assertEquals(EAnimationDirection.REVERSE, set.clip("walk").direction());
        assertEquals(4, set.clip("walk").frameCount());
        // The repeat of a ping-pong counts each way in Aseprite: one is a clip of one way, two are one turn
        AnimationClip attack = set.clip("attack");
        assertEquals(EAnimationDirection.FORWARD, attack.direction());
        assertEquals(1, attack.repeat());
        assertEquals(3, attack.frameCount());
        assertEquals(EAnimationDirection.PING_PONG_REVERSE, set.clip("spin").direction());
        assertEquals(1, set.clip("spin").repeat());
    }

    // A file exported by Aseprite 1.3.18 itself (its sprite: tools/aseprite_lantern.lua), where the others are written
    // by hand in its format
    @Test
    void aRealExportOfAsepriteIsRead() {
        AnimationSetData set = read("lantern", "animations/lantern.aseprite.json");
        Vector4i box = new Vector4i();

        assertEquals("lantern", set.textureName(), "meta.image is the name of the sheet alone, written elsewhere or not");
        assertEquals(List.of("fall", "still", "sway", "settle", "gust"), set.clipNames());
        AnimationClip fall = set.clip("fall");
        assertEquals(EAnimationDirection.REVERSE, fall.direction());
        assertEquals(1, fall.repeat(), "a repeat is a text in the export");
        assertEquals(6, fall.frameCount());
        assertEquals(new Vector4i(16, 0, 16, 16), fall.frame(1).getFramePositionReference());
        assertEquals(0.15f, fall.frame(1).duration(), 1e-6f);
        assertTrue(set.clip("still").isLooping(), "no repeat in the export of a tag that loops");

        // Two ways are a turn, three are written frame by frame, one is a clip of this way
        AnimationClip sway = set.clip("sway");
        assertEquals(EAnimationDirection.PING_PONG, sway.direction());
        assertEquals(1, sway.repeat());
        assertEquals(3, sway.frameCount());
        AnimationClip settle = set.clip("settle");
        assertEquals(EAnimationDirection.FORWARD, settle.direction());
        assertEquals(1, settle.repeat());
        int[] columns = new int[settle.frameCount()];
        for (int frame = 0; frame < columns.length; ++frame)
            columns[frame] = settle.frame(frame).getFramePositionReference().x / 16;
        assertArrayEquals(new int[]{2, 3, 4, 3, 2, 3, 4}, columns);
        AnimationClip gust = set.clip("gust");
        assertEquals(EAnimationDirection.REVERSE, gust.direction());
        assertEquals(1, gust.repeat());
        assertEquals(3, gust.frameCount());

        // The slices with one key: the origin by its pivot, a point, a box; the data of a cel of the layer events
        assertEquals(new Vector2i(8, 16), sway.frame(0).getOriginReference());
        int flame = sway.pointIndex("flame");
        assertEquals(1, sway.frame(2).pointX(flame));
        assertEquals(-14, sway.frame(2).pointY(flame));
        assertEquals(new Vector4i(-5, -15, 10, 4), sway.frame(0).box(sway.boxIndex("glass"), box));
        assertEquals(0, sway.frame(0).eventCount());
        assertEquals(2, sway.frame(1).eventCount());
        assertEquals("glow", sway.frame(1).event(0));
        assertEquals("creak", sway.frame(1).event(1));
    }

    @Test
    void theFramesGiveTheirRectanglesAndDurations() {
        AnimationClip attack = knight().clip("attack");

        FrameData first = attack.frame(0);
        assertEquals(new Vector4i(32, 0, 16, 16), first.getFramePositionReference());
        assertEquals(0.15f, first.duration(), 1e-6f, "milliseconds to seconds");
        assertEquals(0.2f, attack.frame(2).duration(), 1e-6f);
    }

    @Test
    void theSliceOriginIsTheOriginOfItsFrames() {
        AnimationSetData set = knight();

        // Without pivot: the center of the bottom of its box; with: its pivot, from its key on
        assertEquals(new Vector2i(8, 16), set.clip("idle").frame(0).getOriginReference());
        assertEquals(new Vector2i(8, 16), set.clip("attack").frame(1).getOriginReference());
        assertEquals(new Vector2i(7, 14), set.clip("attack").frame(2).getOriginReference());
    }

    @Test
    void theSlicesArePointsAndBoxesFromTheOriginKeyByKey() {
        AnimationSetData set = knight();
        Vector4i box = new Vector4i();

        AnimationClip idle = set.clip("idle");
        int hand = idle.pointIndex("hand");
        assertEquals(4, idle.frame(0).pointX(hand));
        assertEquals(-8, idle.frame(0).pointY(hand));
        assertEquals(new Vector4i(-4, -14, 8, 14), idle.frame(1).box(idle.boxIndex("hurt"), box));
        assertEquals(-1, idle.boxIndex("hit"), "no key in its frames");

        AnimationClip attack = set.clip("attack");
        hand = attack.pointIndex("hand");
        // The key of frame 2 holds until the end, from an origin moved at frame 4
        assertEquals(6, attack.frame(0).pointX(hand));
        assertEquals(-10, attack.frame(0).pointY(hand));
        assertEquals(7, attack.frame(2).pointX(hand));
        assertEquals(-8, attack.frame(2).pointY(hand));
        assertEquals(new Vector4i(-3, -12, 8, 14), attack.frame(2).box(attack.boxIndex("hurt"), box));

        int hit = attack.boxIndex("hit");
        assertFalse(attack.frame(0).hasBox(hit), "before its first key");
        assertEquals(new Vector4i(2, -12, 6, 6), attack.frame(1).box(hit, box));
    }

    @Test
    void theCelsOfTheLayerEventsAreTheEvents() {
        AnimationClip walk = knight().clip("walk");

        assertEquals(0, walk.frame(0).eventCount());
        assertEquals(1, walk.frame(1).eventCount());
        assertEquals("step", walk.frame(1).event(0));
        assertEquals(2, walk.frame(3).eventCount());
        assertEquals("step", walk.frame(3).event(0));
        assertEquals("swing", walk.frame(3).event(1));
    }

    @Test
    void variantsOfTheFieldsAreRead() {
        List<LogEntry> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING)
                warnings.add(entry);
        };
        Logger.AddListener(listener);
        AnimationSetData[] read = new AnimationSetData[1];
        try {
            OutputCapture.errorsOf(() -> read[0] = read("variants", "animations/variants.aseprite.json"));
        } finally {
            Logger.RemoveListener(listener);
        }

        AnimationClip only = read[0].clip("only");
        assertEquals(3, only.repeat(), "a repeat written as a number");
        // width / height, a trimmed frame: its origin in the frame packed
        assertEquals(new Vector4i(16, 0, 12, 13), only.frame(1).getFramePositionReference());
        assertEquals(new Vector2i(8, 16), only.frame(0).getOriginReference());
        assertEquals(new Vector2i(6, 13), only.frame(1).getOriginReference());
        // A slice of no size: a point
        int eye = only.pointIndex("eye");
        assertEquals(2, only.frame(1).pointX(eye));
        assertEquals(-11, only.frame(1).pointY(eye));

        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).message().contains("variants.aseprite.json"), warnings.get(0).message());
        assertTrue(warnings.get(0).message().contains("2"), "the frame out of every tag");
    }

    @Test
    void withoutTagOneClipOfEveryFrameNamedLikeTheSet() {
        AnimationSetData set = read("untagged", "animations/untagged.aseprite.json");

        assertEquals(List.of("untagged"), set.clipNames());
        assertEquals(2, set.clip("untagged").frameCount());
    }

    @Test
    void brokenFilesAreErrorsOfTheResource() {
        assertFails("bad/hash.aseprite.json", "json-array");
        assertFails("bad/noimage.aseprite.json", "missing.png");
        assertFails("bad/zero.aseprite.json", "frames[0].duration");
    }

    private void assertFails(String path, String part) {
        ResourceException e = assertThrows(ResourceException.class, () -> read("bad", path));
        assertTrue(e.getMessage().contains(path), e.getMessage());
        assertTrue(e.getMessage().contains(part), e.getMessage());
    }

    @Test
    void theLoaderNamesAnExportWithoutItsDoubleExtension() {
        AnimationSetLoader loader = LoaderTestAccess.attached(new AnimationSetLoader(), TestFiles.path("aseprite"));

        assertEquals("knight", loader.filterFile("animations/knight.aseprite.json"));
        assertEquals("walk", loader.filterFile("animations/walk.anim"));
        assertNull(loader.filterFile("animations/notes.json"));
        assertTrue(resources.getResourceNames(AnimationSetData.class).contains("knight"));
    }

    @Test
    void theLongestExtensionWins() {
        ResourceReaders readers = ResourceReaders.of(List.of(new AnimationSetReader(), new AsepriteAnimationReader(),
                new TextTileMapReader()));

        assertInstanceOf(AsepriteAnimationReader.class,
                readers.find(AnimationSetData.class, "a/player.ASEPRITE.json"));
        assertEquals(".aseprite.json", readers.extension(AnimationSetData.class, "a/player.aseprite.json"));
        assertInstanceOf(AnimationSetReader.class, readers.find(AnimationSetData.class, "a/v1.2/player.anim"));
        assertNull(readers.find(AnimationSetData.class, "a/player.json"));
        assertNull(readers.find(AnimationSetData.class, "a/.anim"));
        assertNull(readers.find(TileMap.class, "a/player.anim"));
    }
}
