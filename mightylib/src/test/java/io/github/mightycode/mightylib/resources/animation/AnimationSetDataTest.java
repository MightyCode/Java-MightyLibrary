package io.github.mightycode.mightylib.resources.animation;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.DataTypeTestAccess;
import io.github.mightycode.mightylib.resources.LoaderTestAccess;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.TextureDataLoader;
import org.joml.Vector2i;
import org.joml.Vector4i;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The sets of animations: the JSON format (.anim), its defaults and errors with their place, the clips and frames
// built by the code, the reload (the Animation player: AnimationTest)
@ExtendWith(BareEngineExtension.class)
class AnimationSetDataTest {
    @TempDir
    Path folder;

    private Resources resources;

    @BeforeEach
    void setUp() throws IOException {
        MainThreadTestAccess.setCurrentAsMain();
        Files.createDirectories(folder.resolve("textures"));
        ImageIO.write(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), "png",
                folder.resolve("textures/hero.png").toFile());
        write("textures/textures.json", "{\"textures\": {\"hero\": {\"file\": \"hero.png\", \"qualityType\": \"pixelart\"}}}");
        resources = new Resources(new Resources.AllResourcesMethod(), 1, LoaderTestAccess.sources(folder),
                List.of(new TextureDataLoader(), new AnimationSetLoader()));
        resources.init();
    }

    private void write(String path, String content) throws IOException {
        Path file = folder.resolve(path);
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    private AnimationSetData read(String content) throws IOException {
        write("animations/walk.anim", content);
        AnimationSetData data = new AnimationSetData("walk", "animations/walk.anim");
        new AnimationSetReader().read(data, resources);
        return data;
    }

    private void assertFails(String content, String... parts) {
        ResourceException e = assertThrows(ResourceException.class, () -> read(content));
        assertTrue(e.getMessage().contains("animations/walk.anim"), e.getMessage());
        for (String part : parts)
            assertTrue(e.getMessage().contains(part), e.getMessage());
    }

    private static String oneClip(String frames) {
        return "{\"texture\": \"hero\", \"clips\": {\"run\": {\"frames\": [" + frames + "]}}}";
    }

    @Test
    void theFileGivesTheTextureTheClipsAndTheFrames() throws IOException {
        AnimationSetData set = read("{\"texture\": \"hero\", \"origin\": [8, 16], \"clips\": {"
                + "\"run\": {\"direction\": \"pingpong\", \"repeat\": 3, \"frames\": ["
                + "{\"rect\": [0, 0, 16, 16], \"duration\": 0.1, \"points\": {\"hand\": [6, -10]},"
                + " \"boxes\": {\"hurt\": [-5, -16, 10, 16]}, \"events\": [\"step\", \"dust\"]},"
                + "{\"rect\": [16, 0, 16, 16], \"duration\": 0.25, \"origin\": [7, 15]}]}}}");

        assertEquals("hero", set.textureName());
        assertEquals(1, set.clipCount());
        AnimationClip run = set.clip("run");
        assertSame(run, set.clip(0));
        assertEquals(EAnimationDirection.PING_PONG, run.direction());
        assertEquals(3, run.repeat());
        assertFalse(run.isLooping());
        assertEquals(2, run.frameCount());
        assertEquals(0.35f, run.duration(), 1e-6f);

        FrameData first = run.frame(0);
        assertEquals(new Vector4i(0, 0, 16, 16), first.getFramePositionReference());
        assertEquals(0.1f, first.duration());
        assertEquals(new Vector2i(8, 16), first.getOriginReference(), "the origin of the set");
        int hand = run.pointIndex("hand");
        assertTrue(first.hasPoint(hand));
        assertEquals(6, first.pointX(hand));
        assertEquals(-10, first.pointY(hand));
        assertEquals(new Vector4i(-5, -16, 10, 16), first.box(run.boxIndex("hurt"), new Vector4i()));
        assertEquals(2, first.eventCount());
        assertEquals("step", first.event(0));
        assertEquals("dust", first.event(1));

        FrameData second = run.frame(1);
        assertEquals(new Vector2i(7, 15), second.getOriginReference(), "the origin of the frame");
        assertFalse(second.hasPoint(hand));
        assertFalse(second.hasBox(run.boxIndex("hurt")));
        assertEquals(0, second.eventCount());
    }

    @Test
    void withoutDirectionNorRepeatAClipLoopsForward() throws IOException {
        AnimationClip clip = read(oneClip("{\"rect\": [0, 0, 1, 1], \"duration\": 1}")).clip("run");

        assertEquals(EAnimationDirection.FORWARD, clip.direction());
        assertTrue(clip.isLooping());
        assertEquals(new Vector2i(0, 0), clip.frame(0).getOriginReference());
    }

    @Test
    void theClipsKeepTheOrderOfTheFile() throws IOException {
        String frame = "{\"frames\": [{\"rect\": [0, 0, 1, 1], \"duration\": 1}]}";
        AnimationSetData set = read("{\"texture\": \"hero\", \"clips\": {\"walk\": " + frame + ", \"idle\": " + frame
                + ", \"attack\": " + frame + ", \"zed\": " + frame + ", \"a\": " + frame + "}}");

        assertEquals(List.of("walk", "idle", "attack", "zed", "a"), set.clipNames());
        assertEquals("attack", set.clip(2).name());
    }

    @Test
    void theNamesAreInterned() throws IOException {
        AnimationClip clip = read(oneClip("{\"rect\": [0, 0, 1, 1], \"duration\": 1, \"points\": {\"hand\": [0, 0]},"
                + " \"events\": [\"step\"]}")).clip("run");

        assertSame("step", clip.frame(0).event(0));
        assertSame("hand", clip.pointName(0));
        // A name built at run time is found too
        assertEquals(0, clip.pointIndex(new String(new char[]{'h', 'a', 'n', 'd'})));
        assertEquals(-1, clip.pointIndex("foot"));
        assertEquals(-1, clip.boxIndex("hurt"));
    }

    @Test
    void aTexturePathIsRelativeToTheFile() throws IOException {
        AnimationSetData set = read("{\"texture\": \"../textures/hero.png\", \"clips\": {\"run\": {\"frames\": ["
                + "{\"rect\": [0, 0, 1, 1], \"duration\": 1}]}}}");

        assertEquals("hero", set.textureName());
    }

    // The set written by tools/cut_sheet.py (its reference, kept up to date by tools/tests/test_cut_sheet.py): 3 clips
    // of cells of 16 x 16 at the origin of the set (8, 16), a box "bounds" per frame standing on that origin; its sheet
    // declared in textures.json like any texture
    @Test
    void theSetOfToolsCutSheetIsRead() throws IOException {
        Files.copy(TestFiles.path("cutsheet/textures/cutSheet.png"), folder.resolve("textures/cutSheet.png"));
        write("textures/textures.json", "{\"textures\": {\"hero\": {\"file\": \"hero.png\", \"qualityType\": \"pixelart\"},"
                + " \"cutSheet\": {\"file\": \"cutSheet.png\", \"qualityType\": \"pixelart\"}}}");
        resources = new Resources(new Resources.AllResourcesMethod(), 1, LoaderTestAccess.sources(folder),
                List.of(new TextureDataLoader(), new AnimationSetLoader()));
        resources.init();
        String text = new String(Files.readAllBytes(TestFiles.path("cutsheet/animations/cutSheet.anim")),
                StandardCharsets.UTF_8);
        AnimationSetData set = read(text);

        assertEquals("cutSheet", set.textureName());
        assertEquals(List.of("idle", "walk", "attack"), set.clipNames());
        assertTrue(set.clip("walk").isLooping());
        assertEquals(1, set.clip("attack").repeat());
        int frames = 0;
        for (String name : set.clipNames()) {
            AnimationClip clip = set.clip(name);
            int bounds = clip.boxIndex("bounds");
            for (int i = 0; i < clip.frameCount(); ++i, ++frames) {
                FrameData frame = clip.frame(i);
                assertEquals(new Vector4i(i * 16, set.clipNames().indexOf(name) * 16, 16, 16),
                        frame.getFramePositionReference(), name + " " + i);
                assertEquals(new Vector2i(8, 16), frame.getOriginReference());
                Vector4i box = frame.box(bounds, new Vector4i());
                assertEquals(0, box.y + box.w, name + " " + i + ": the feet on the origin");
                assertTrue(box.x >= -8 && box.x + box.z <= 8, name + " " + i + ": inside the cell");
            }
        }
        assertEquals(15, frames);
    }

    @Test
    void errorsNameTheFileAndThePlace() {
        assertFails("not json", "not a JSON object");
        assertFails("{\"clips\": {}}", "texture");
        assertFails("{\"texture\": \"hero\"}", "clips");
        assertFails("{\"texture\": \"hero\", \"clips\": {}}", "clips", "at least one clip");
        assertFails("{\"texture\": \"hero\", \"clips\": {\"run\": {\"frames\": []}}}", "clips.run.frames");
        assertFails(oneClip("{\"rect\": [0, 0, 1, 1], \"duration\": 1}, {\"rect\": [0, 0, 1, 1], \"duration\": 0}"),
                "clips.run.frames[1].duration", "greater than 0");
        assertFails(oneClip("{\"rect\": [0, 0, 1], \"duration\": 1}"), "clips.run.frames[0].rect");
        assertFails(oneClip("{\"rect\": [0, 0, 1, 1.5], \"duration\": 1}"), "clips.run.frames[0].rect[3]");
        assertFails(oneClip("{\"duration\": 1}"), "clips.run.frames[0].rect");
        assertFails(oneClip("{\"rect\": [0, 0, 1, 1]}"), "clips.run.frames[0].duration");
        assertFails(oneClip("{\"rect\": [0, 0, 1, 1], \"duration\": 1, \"points\": {\"hand\": [0]}}"),
                "clips.run.frames[0].points.hand");
        assertFails(oneClip("{\"rect\": [0, 0, 1, 1], \"duration\": 1, \"boxes\": {\"hurt\": [0, 0, -1, 1]}}"),
                "clips.run.frames[0].boxes.hurt");
        assertFails(oneClip("{\"rect\": [0, 0, 1, 1], \"duration\": 1, \"events\": [3]}"),
                "clips.run.frames[0].events[0]");
        assertFails("{\"texture\": \"hero\", \"clips\": {\"run\": {\"direction\": \"sideways\", \"frames\": ["
                + "{\"rect\": [0, 0, 1, 1], \"duration\": 1}]}}}", "clips.run.direction");
        assertFails("{\"texture\": \"hero\", \"clips\": {\"run\": {\"repeat\": -1, \"frames\": ["
                + "{\"rect\": [0, 0, 1, 1], \"duration\": 1}]}}}", "clips.run.repeat");
        assertFails("{\"texture\": \"../textures/none.png\", \"clips\": {\"run\": {\"frames\": ["
                + "{\"rect\": [0, 0, 1, 1], \"duration\": 1}]}}}", "none.png");
    }

    @Test
    void theDirectionsOfTheFiles() {
        for (EAnimationDirection direction : EAnimationDirection.values())
            assertSame(direction, EAnimationDirection.FromJson(direction.jsonName()));
        assertSame(EAnimationDirection.PING_PONG, EAnimationDirection.FromJson("Ping-Pong"));
        assertSame(EAnimationDirection.PING_PONG_REVERSE, EAnimationDirection.FromJson("pingpongreverse"));
        assertNull(EAnimationDirection.FromJson("up"));
    }

    @Test
    void theBuilderRefusesWhatCannotBePlayed() {
        assertThrows(IllegalStateException.class, () -> AnimationClip.builder("empty").build());
        assertThrows(IllegalStateException.class, () -> AnimationClip.builder("noFrame").point("hand", 0, 0));
        assertThrows(IllegalArgumentException.class, () -> AnimationClip.builder("zero").frame(0, 0, 1, 1, 0f));
        assertThrows(IllegalArgumentException.class,
                () -> AnimationClip.builder("infinite").frame(0, 0, 1, 1, Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> AnimationClip.builder("back").repeat(-1));
        AnimationClip clip = AnimationClip.builder("one").frame(0, 0, 1, 1, 1f).build();
        assertThrows(IllegalArgumentException.class,
                () -> new AnimationSetData("twice", null).setContent("hero", List.of(clip, clip)));
    }

    @Test
    void aNewSetHasNoClipAndTheErrorTexture() {
        AnimationSetData set = new AnimationSetData("walk", "walk.anim");
        assertEquals("error", set.textureName());
        assertEquals(0, set.clipCount());
        assertNull(set.clip("run"));
        // internLoad asks Resources for the texture only when there are clips
        assertFalse(set.internLoad());
    }

    @Test
    void unloadingEmptiesTheSet() throws IOException {
        AnimationSetData set = read(oneClip("{\"rect\": [0, 0, 1, 1], \"duration\": 1}"));

        set.internUnload();

        assertEquals("error", set.textureName());
        assertEquals(0, set.clipCount());
    }

    @Test
    void reloadExchangesTheWholeSet() throws IOException {
        AnimationSetData current = read(oneClip("{\"rect\": [0, 0, 1, 1], \"duration\": 1}"));
        AnimationSetData newer = new AnimationSetData("walk", "animations/walk.anim");
        newer.setContent("villain", List.of(AnimationClip.builder("idle").frame(0, 0, 2, 2, 1f).build(),
                AnimationClip.builder("jump").frame(2, 0, 2, 2, 1f).build()));

        current.swapContent(newer);

        assertEquals("villain", current.textureName());
        assertEquals(List.of("idle", "jump"), current.clipNames());
        assertNull(current.clip("run"));
        assertEquals("hero", newer.textureName());
        assertEquals(List.of("run"), newer.clipNames());
    }

    @Test
    void reloadCopyIsASetOfTheSameSource() {
        AnimationSetData copy = (AnimationSetData) new AnimationSetData("walk", "res/walk.anim").createReloadCopy();
        assertEquals("walk", copy.getDataName());
        assertEquals("res/walk.anim", copy.path());
    }

    @Test
    void theDetailsGiveTheTextureAndTheClips() throws IOException {
        AnimationSetData set = read(oneClip("{\"rect\": [0, 0, 1, 1], \"duration\": 1}"));
        JSONObject details = new JSONObject();
        DataTypeTestAccess.describeDetails(set, details);

        assertEquals("hero", details.getString("texture"));
        assertEquals("run", details.getJSONArray("clips").getString(0));
    }

    @Test
    void theLoaderFindsTheFilesOfItsReaders() {
        AnimationSetLoader loader = LoaderTestAccess.attached(new AnimationSetLoader(), folder);
        assertEquals("walk", loader.filterFile("res/anim/walk.anim"));
        assertNull(loader.filterFile("res/anim/walk.png"));
        assertEquals(AnimationSetData.class, loader.getType());
    }
}
