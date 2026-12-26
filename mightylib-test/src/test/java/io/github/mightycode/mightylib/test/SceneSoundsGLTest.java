package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.Context;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.Music;
import io.github.mightycode.mightylib.resources.sound.MusicData;
import io.github.mightycode.mightylib.resources.sound.MusicLoader;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.sounds.ESoundState;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundListener;
import io.github.mightycode.mightylib.sounds.ISoundGroup;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.ISoundStream;
import io.github.mightycode.mightylib.sounds.ISoundStreamSource;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.nio.ShortBuffer;
import java.nio.file.Paths;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sounds of a scene stop when it ends, those launched by the view of its second window and by its unload too; a
 * sound across the scenes goes on, and is a leak while nothing stops it. The placed sounds of a scene are heard from
 * the center of its camera.
 */
@MightySceneTest(config = SceneSoundsGLTest.Config.class, sources = "src/test/resources/scene-sounds")
class SceneSoundsGLTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .addPlugin(new IPlugin() {
                        @Override
                        public String namespace() {
                            return "scenesounds";
                        }

                        @Override
                        public void register(EngineRegistry registry) {
                            registry.resources().add(new SoundLoader()).add(new MusicLoader());
                        }
                    });
        }
    }

    // The beep of the engine: a sound without file
    private static SoundSettings beep() {
        return new SoundSettings(Resources.FALLBACK_NAME).loop();
    }

    static final class SoundScene extends Scene {
        ISound own;
        ISound across;
        ISound ofTheWindow;
        ISound last;

        @Override
        public void launch(String[] args) {
            own = engine().sound().play(beep());
            across = engine().sound().play(beep().acrossScenes());
            openWindow(new WindowConfig("Second").setSize(64, 64), new SoundView(this));
        }

        @Override
        public void unload() {
            last = engine().sound().play(beep());
            super.unload();
        }
    }

    static final class SoundView extends WindowView {
        private final SoundScene scene;

        SoundView(SoundScene scene) {
            this.scene = scene;
        }

        @Override
        public void update() {
            super.update();
            if (scene.ofTheWindow == null)
                scene.ofTheWindow = engine().sound().play(beep());
        }
    }

    @Test
    void theSoundsOfASceneStopWithIt(SceneRunner runner) {
        SoundScene scene = new SoundScene();
        runner.start(() -> scene).untilLoaded().frames(3);
        ISoundService sound = runner.engine().engine().sound();
        assertTrue(sound.isSilent());
        assertEquals(ESoundState.PLAYING, scene.own.state());
        assertEquals(ESoundState.PLAYING, scene.across.state());
        assertEquals(ESoundState.PLAYING, scene.ofTheWindow.state());
        assertEquals(3, sound.getUsedVoices());

        runner.toEmptyScene().untilLoaded().frames(2);
        assertEquals(ESoundState.ENDED, scene.own.state());
        assertEquals(ESoundState.ENDED, scene.ofTheWindow.state());
        assertEquals(ESoundState.ENDED, scene.last.state());
        assertEquals(ESoundState.PLAYING, scene.across.state());
        assertEquals(1, runner.leakSnapshot().get("sound.acrossScenes"));

        scene.across.stop();
        assertEquals(0, sound.getUsedVoices());
        runner.frames(1);
        assertEquals(0, runner.leakSnapshot().get("sound.acrossScenes"));
    }

    // Generated, without end
    private static final class Silence implements ISoundStreamSource {
        @Override
        public int channels() { return 1; }

        @Override
        public int sampleRate() { return 8000; }

        @Override
        public long frames() { return ENDLESS; }

        @Override
        public long bytes() { return 0; }

        @Override
        public ISoundStream open() {
            return new ISoundStream() {
                @Override
                public int read(ShortBuffer samples) {
                    int count = samples.remaining();
                    while (samples.hasRemaining())
                        samples.put((short) 0);
                    return count;
                }

                @Override
                public void seek(long frame) {}

                @Override
                public void close() {}
            };
        }

        @Override
        public void release() {}
    }

    static final class MusicScene extends Scene {
        @Override
        public void launch(String[] args) {
            engine().resources().addResourceAndSetUp(MusicData.class,
                    new MusicData("wind", Music.builder().layer("wind", Silence::new).bpm(60).build()));
            engine().music().play("wind");
        }
    }

    @Test
    void theMusicGoesOnFromASceneToTheNext(SceneRunner runner) {
        runner.start(MusicScene::new).untilLoaded().frames(3);
        Engine engine = runner.engine().engine();
        assertEquals("wind", engine.music().current());
        ISoundGroup group = engine.sound().getGroups().get(0);
        assertEquals(ESoundState.PLAYING, group.state());
        double beat = engine.music().beat();

        runner.toEmptyScene().untilLoaded().frames(2);
        assertEquals(List.of(group), engine.sound().getGroups());
        assertEquals(ESoundState.PLAYING, group.state());
        assertTrue(engine.music().beat() > beat);
        assertEquals(0, runner.leakSnapshot().get("sound.acrossScenes"), "not a leak");

        engine.music().stop();
        runner.frames(1);
        assertEquals(List.of(group), engine.sound().getGroups(), "in its fade");
        runner.toEmptyScene();
        assertEquals(List.of(), engine.sound().getGroups(), "waited for");
        engine.resources().deleteResource(MusicData.class, "wind");
    }

    // A music of the files of the game, launched and never stopped
    static final class FileMusicScene extends Scene {
        @Override
        public void launch(String[] args) {
            engine().music().play("silence");
        }
    }

    // The music left by a test is stopped by the kit: neither a leak nor heard by the next test (both orders)
    private static void leavesItsMusic(SceneRunner runner) {
        Engine engine = runner.engine().engine();
        assertNull(engine.music().current(), "the music of the other test");
        assertEquals(List.of(), engine.sound().getGroups());
        runner.start(FileMusicScene::new).untilLoaded().frames(3);
        assertEquals("silence", engine.music().current());
        assertEquals(1, engine.sound().getGroups().size());
    }

    @Test
    void theMusicLeftByATestIsNotALeak(SceneRunner runner) {
        leavesItsMusic(runner);
    }

    @Test
    void theMusicLeftByATestIsNotHeardInTheNext(SceneRunner runner) {
        leavesItsMusic(runner);
    }

    static final class PlacedScene extends Scene {
        ISoundListener listener;
        ISound placed;
        ISound across;

        @Override
        public void launch(String[] args) {
            camera2D().setViewCenter(500, 300);
            float quarter = camera2D().getViewWidth() / 4;
            listener = engine().sound().getListener();
            placed = engine().sound().play(beep().node(null).position(500 + quarter, 300));
            across = engine().sound().play(beep().node(null).position(500 - quarter, 300).acrossScenes());
        }
    }

    @Test
    void theSoundsOfASceneAreHeardFromTheCenterOfItsCamera(SceneRunner runner) {
        PlacedScene scene = new PlacedScene();
        runner.start(() -> scene).untilLoaded().frames(2);
        ISoundService sound = runner.engine().engine().sound();
        assertEquals(new Vector2f(500, 300), scene.listener.position(new Vector2f()));
        assertEquals(0.75f, scene.placed.distanceVolume(), 1e-3f);
        assertEquals(0.5f * ISoundService.DEFAULT_PAN_STRENGTH, scene.placed.pan(), 1e-3f);

        scene.camera2D().setZoomLevel(2);
        scene.camera2D().setViewCenter(500, 300);
        runner.frames(1);
        assertEquals(0.75f, scene.placed.distanceVolume(), 1e-3f, "whatever the zoom");
        scene.camera2D().setViewCenter(scene.placed.position(new Vector2f()).x, 300);
        runner.frames(1);
        assertEquals(1, scene.placed.distanceVolume(), 1e-3f);
        assertEquals(0.5f, scene.across.distanceVolume(), 1e-3f);

        runner.toEmptyScene().untilLoaded().frames(2);
        assertEquals(ESoundState.ENDED, scene.placed.state());
        assertEquals(0.5f, scene.across.distanceVolume(), 1e-3f, "as heard at the end of its scene");
        assertNotSame(scene.listener, sound.getListener());
        scene.across.stop();
        runner.frames(1);
    }

    private static double listenerX(SceneRunner runner) {
        CompletableFuture<CommandResult> result = runner.engine().engine().commands().submit("sounds");
        runner.frames(1);
        return result.join().getData().getJSONObject("listener").getDouble("x");
    }

    @Test
    void theCommandGivesTheListenerOfTheTargetedWindow(SceneRunner runner) {
        PlacedScene scene = new PlacedScene();
        runner.toEmptyScene().untilLoaded().frames(1);
        Engine engine = runner.engine().engine();
        engine.sound().getListener().setPosition(7, 0);
        Context second = engine.openContext("sounds-second", new WindowConfig("Second").setSize(64, 64), () -> scene);
        try {
            for (int i = 0; i < 100 && scene.listener == null; ++i)
                runner.frames(1);
            assertNotNull(scene.listener, "launched");
            assertEquals(7, listenerX(runner));
            engine.setCommandWindow(second.getMainWindow());
            assertEquals(500, listenerX(runner));
        } finally {
            engine.setCommandWindow(null);
            if (scene.across != null)
                scene.across.stop();
            second.requestClose();
            runner.frames(2);
        }
    }
}
