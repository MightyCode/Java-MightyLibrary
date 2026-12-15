package io.github.mightycode.mightylib.resources.animation;

import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.WorkersTestAccess;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.LoaderTestAccess;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.internal.BatchLoader;
import io.github.mightycode.mightylib.resources.texture.TextureDataLoader;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * A Resources of the tests of the animations, without engine: the textures, the sets of animations and their
 * fallbacks. A sheet "hero" of 32 x 16 pixels and its set "hero": "walk" played once and "walkLoop" looping, 3 frames
 * of 0.25, 0.5 and 1 s (exact in binary, origins (1, 2), (3, 4), (5, 6)); "run": 2 frames of 0.5 s, looping. Only the
 * fallbacks are loaded at first; load() loads the set and the sheet.
 */
public final class AnimationResources {
    public static final String SET = "hero";
    public static final String WALK = "walk";
    public static final String WALK_LOOP = "walkLoop";
    public static final String RUN = "run";
    public static final int SHEET_WIDTH = 32;
    public static final int SHEET_HEIGHT = 16;
    // Times of the frames of walk
    public static final float FIRST = 0.25f;
    public static final float SECOND = 0.5f;
    public static final float THIRD = 1f;
    public static final float WALK_TIME = FIRST + SECOND + THIRD;

    private static final long TIMEOUT_MILLISECONDS = 10_000;

    private final Resources resources;

    private AnimationResources(Resources resources) {
        this.resources = resources;
    }

    public static AnimationResources create(Path folder) throws IOException {
        return create(folder, "");
    }

    // With more clips in the set: "name": {...} separated by commas, written in the object of the clips
    public static AnimationResources create(Path folder, String moreClips) throws IOException {
        MainThreadTestAccess.setCurrentAsMain();
        WorkersTestAccess.ensureThreads(2);

        Files.createDirectories(folder.resolve("textures"));
        ImageIO.write(new BufferedImage(SHEET_WIDTH, SHEET_HEIGHT, BufferedImage.TYPE_INT_ARGB), "png",
                folder.resolve("textures/hero.png").toFile());
        write(folder.resolve("textures/textures.json"),
                "{\"textures\": {\"hero\": {\"file\": \"hero.png\", \"qualityType\": \"pixelart\"}}}");
        String walkFrames = "[{\"rect\": [0, 0, 8, 8], \"origin\": [1, 2], \"duration\": 0.25},"
                + "{\"rect\": [8, 0, 8, 8], \"origin\": [3, 4], \"duration\": 0.5},"
                + "{\"rect\": [16, 0, 8, 16], \"origin\": [5, 6], \"duration\": 1}]";
        write(folder.resolve("animations/" + SET + ".anim"), "{\"texture\": \"hero\", \"clips\": {"
                + "\"" + WALK + "\": {\"repeat\": 1, \"frames\": " + walkFrames + "},"
                + "\"" + WALK_LOOP + "\": {\"frames\": " + walkFrames + "},"
                + "\"" + RUN + "\": {\"frames\": [{\"rect\": [0, 8, 8, 8], \"duration\": 0.5},"
                + "{\"rect\": [8, 8, 8, 8], \"duration\": 0.5}]}"
                + (moreClips.isEmpty() ? "" : "," + moreClips) + "}}");
        // The first batch and that of the engine are empty: only the fallbacks at first
        write(folder.resolve("batchs/start.batch"), "{\"batchs\":[]}");
        write(folder.resolve("batchs/" + EngineResources.ENGINE_BATCH + ".batch"), "{\"batchs\":[]}");
        write(folder.resolve("batchs/animations.batch"), "{\"batchs\":["
                + "{\"type\":\"TextureData\",\"files\":[\"hero\"],\"regex\":[]},"
                + "{\"type\":\"AnimationSetData\",\"files\":[\"" + SET + "\"],\"regex\":[]}]}");

        // The texture loader first: its fallback is the texture of the fallback animation
        Resources resources = new Resources(new Resources.BatchResourcesMethod("start"), 2,
                LoaderTestAccess.sources(folder), List.of(new TextureDataLoader(), new AnimationSetLoader(),
                new BatchLoader()));
        resources.init();
        resources.load();
        return new AnimationResources(resources);
    }

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    public Resources resources() {
        return resources;
    }

    public AnimationSetData set() {
        return resources.getResource(AnimationSetData.class, SET);
    }

    // Loads the set and its sheet, plays the main loop until done
    public AnimationResources load() throws InterruptedException {
        resources.loadBatch("animations");
        long end = System.currentTimeMillis() + TIMEOUT_MILLISECONDS;
        while (!resources.finishedCurrentLoading() || !set().isLoaded()) {
            if (System.currentTimeMillis() > end)
                fail("Animations still loading after " + TIMEOUT_MILLISECONDS + " ms");
            resources.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        }
        MainThreadTestAccess.processAll();
        return this;
    }

    // A player of this clip of the set
    public Animation animation(String clip) {
        Animation animation = new Animation(resources);
        animation.init(set(), clip);
        return animation;
    }
}
