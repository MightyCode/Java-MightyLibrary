package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.text.FontFace;
import io.github.mightycode.mightylib.integrations.links.LinkService;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.KitEngineAccess;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.resources.map.TileSetLoader;
import io.github.mightycode.mightylib.resources.texture.Icon;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandCondition;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

// The headless engine of the kit: started as a game, driven by the test, its process-wide state reset when closed
class HeadlessTestEngineTest {
    private static final float TICK = 1f / 50f;

    // A game of the tests: one command that answers the current time
    static final class Game implements IPlugin {
        @Override
        public String namespace() {
            return "kitgame";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().add(new TileSetLoader());
            registry.commands().register(new BaseCommand(Identifier.of("kitgame", "time"), ECommandLevel.USER,
                    "Answers the time of the game") {
                @Override
                protected void syntax(CommandNode root) {
                    root.executes(context -> CommandResult.ok(Double.toString(GameTime.RealTime())));
                }
            });
        }
    }

    static EngineConfig config(Path gameFolder) {
        return new EngineConfig()
                .setResourcesFolder(gameFolder.toString())
                .setTps(50)
                .setResourcesLoadingMethod(new Resources.AllResourcesMethod())
                .addPlugin(new Game());
    }

    private static void image(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB), "png", file.toFile());
    }

    @Test
    void theFolderOfTheTestIsAboveTheGame(@TempDir Path game, @TempDir Path test) throws IOException {
        image(test.resolve("textures/kit_dot.png"));
        Files.write(test.resolve("textures/textures.json"),
                "{\"textures\": {\"kit_dot\": {\"file\": \"kit_dot.png\", \"qualityType\": \"realistic\"}}}".getBytes(StandardCharsets.UTF_8));

        try (TestEngine engine = MightyTest.headless(config(game)).addSource(test).start().loadUntilDone()) {
            TextureData dot = engine.resources().getResource(TextureData.class, "kit_dot");
            assertNotNull(dot);
            assertTrue(dot.isLoaded());
            assertNotNull(engine.glElementRequests());
            assertTrue(KitEngineAccess.isStrictResources(engine.engine()));
        }
    }

    // AllResourcesMethod: what the game draws is asked before its first scene, once each. Not the resources of the
    // engine out of its batch, nor an image that only tiles are made of
    @Test
    void whatTheGameDrawsIsAskedAtTheStart(@TempDir Path game) throws IOException {
        image(game.resolve("textures/kit_drawn.png"));
        image(game.resolve("textures/kit_tiles.png"));
        image(game.resolve("textures/kit_both.png"));
        write(game.resolve("textures/textures.json"), "{\"textures\": {"
                + "\"kit_drawn\": {\"file\": \"kit_drawn.png\", \"qualityType\": \"realistic\"},"
                + "\"kit_both\": {\"file\": \"kit_both.png\", \"qualityType\": \"realistic\"},"
                + "\"kit_tiles\": {\"file\": \"kit_tiles.png\", \"qualityType\": \"realistic\"}}}");
        for (String tiles : new String[]{"kit_tiles", "kit_both"})
            write(game.resolve("tilesets/" + tiles + ".tileset"), "texture " + tiles + "\ntilesize 2 2\n");
        write(game.resolve("animations/kit_sprite.anim"), "{\"texture\": \"kit_both\", \"clips\": {\"still\": {"
                + "\"frames\": [{\"rect\": [0, 0, 2, 2], \"duration\": 1}]}}}");

        try (TestEngine engine = MightyTest.headless(config(game)).start()) {
            Map<DataType, Integer> requests = engine.glElementRequests();
            assertEquals(1, requests.get(texture(engine, "kit_drawn")));
            assertTrue(texture(engine, "kit_tiles").isLoaded());
            assertTrue(engine.resources().isExistingResource(TileSet.class, "kit_tiles"));
            assertNull(requests.get(texture(engine, "kit_tiles")), "only read by its tile set");
            assertEquals(1, requests.get(texture(engine, "kit_both")), "drawn by a set of animations too");
            assertNotNull(engine.resources().getResource(FontFace.class, "engineSansBold"));
            assertNull(requests.get(engine.resources().getResource(FontFace.class, "engineSansBold")));
        }
    }

    private static TextureData texture(TestEngine engine, String name) {
        return engine.resources().getResource(TextureData.class, name);
    }

    private static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void theIconOfTheGameIsAPngOfItsFolderIcon(@TempDir Path game) throws IOException {
        image(game.resolve("icon/icon.png"));
        image(game.resolve("textures/other.png"));
        try (TestEngine engine = MightyTest.headless(config(game)).start().loadUntilDone()) {
            Icon icon = engine.resources().getResource(Icon.class, "icon");
            assertTrue(icon.isLoaded());
            assertEquals(2, icon.getWidth());
            assertFalse(engine.resources().isExistingResource(Icon.class, "other"));
        }
    }

    // The problems only by default. The lines "--Reference ..." of the kit stay printed whatever the global threshold
    // (tools/references.py)
    @Test
    void theCategoryOfTheKitStaysAtInfoUnlessTheGameSetsIt(@TempDir Path game) {
        try (TestEngine engine = MightyTest.headless(config(game).setLogLevel(ELogLevel.ERROR)).start()) {
            assertEquals(ELogLevel.ERROR, engine.engine().log().getLevel());
            assertEquals(ELogLevel.INFO, engine.engine().log().getLevel(TestEngine.LOG_CATEGORY));
        }
        try (TestEngine engine = MightyTest.headless(config(game).setLogLevel(TestEngine.LOG_CATEGORY, ELogLevel.ERROR))
                .start()) {
            assertEquals(ELogLevel.WARNING, engine.engine().log().getLevel(), "the default of the kit");
            assertEquals(ELogLevel.ERROR, engine.engine().log().getLevel(TestEngine.LOG_CATEGORY));
        }
    }

    @Test
    void theCommandsOfTheGameRun(@TempDir Path game) {
        try (TestEngine engine = MightyTest.headless(config(game)).start()) {
            CommandResult result = engine.execute("kitgame:time");
            assertTrue(result.isSuccess(), result.toString());
            assertEquals(Double.toString(engine.time()), result.getMessage());
        }
    }

    // A headless engine has no camera: a shake, only seen, does nothing (the scripts of a game run on in its tests)
    @Test
    void aShakeOfTheCameraDoesNothingWithoutWindow(@TempDir Path game) {
        try (TestEngine engine = MightyTest.headless(config(game).setMaxCommandAccess(ECommandLevel.DEV)
                .setCommandAccess(ECommandLevel.DEV)).start()) {
            CommandResult shake = engine.execute("lua eval camera.shake(0.3, 2)");
            assertTrue(shake.isSuccess(), shake.toString());
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }

    // A headless engine has no scenes: exit --all leaves it to its owner (here the test) and says so
    // Even with a link service of the game: no test starts the browser of its machine
    @Test
    void theLinksAreCheckedButNotOpened(@TempDir Path game) {
        List<String> opened = new ArrayList<>();
        IPlugin store = new IPlugin() {
            @Override
            public String namespace() {
                return "store";
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.services().replace(EngineServices.LINKS, engine -> new LinkService(engine, opened::add));
            }
        };
        try (TestEngine engine = MightyTest.headless(config(game).addPlugin(store)).start()) {
            assertTrue(engine.engine().links().open("https://example.org"));
            assertFalse(engine.engine().links().open("calc.exe"));
        }
        assertEquals(List.of(), opened);
    }

    @Test
    void exitAllLeavesAHeadlessEngineToItsOwner(@TempDir Path game) {
        try (TestEngine engine = MightyTest.headless(config(game)).start()) {
            CommandResult result = engine.execute("exit --all");
            assertTrue(result.isSuccess(), result.toString());
            assertTrue(result.getMessage().contains("headless engine(s) left to their owner"), result.getMessage());
            assertTrue(result.getData().getJSONArray("headless").toList().contains(engine.engine().name()),
                    result.toString());
            assertFalse(result.getData().getJSONArray("engines").toList().contains(engine.engine().name()),
                    result.toString());

            // It goes on
            double before = engine.time();
            engine.step();
            assertTrue(engine.time() > before);
            assertEquals(engine.time(), GameTime.RealTime(), 1e-9);
        }
    }

    @Test
    void theThreadOfTheTestIsBoundToItsEngine(@TempDir Path game) {
        // The engine kept by the @MightySceneTest classes of the run may rest on this thread
        Engine before = Engine.currentOrNull();
        try (TestEngine engine = MightyTest.headless(config(game)).start()) {
            assertSame(engine.engine(), Engine.current());
            engine.step();
            assertSame(engine.engine(), Engine.current());
        }

        assertSame(before, Engine.currentOrNull());
    }

    @Test
    void theTimeOnlyMovesWithTheTest(@TempDir Path game) {
        try (TestEngine engine = MightyTest.headless(config(game)).start()) {
            // The time of the engine starts at 0, at the end of its setup
            assertEquals(0, engine.time());
            assertEquals(0, GameTime.CurrentTime());
            engine.step();
            assertEquals(TICK, GameTime.DeltaTime(), 1e-6);

            engine.advance(0.5f).step();
            assertEquals(0.5f + TICK, GameTime.RealDeltaTime(), 1e-5);
            // The game moves by 4 ticks at most
            assertEquals(4 * TICK, GameTime.DeltaTime(), 1e-5);
            assertEquals(0.5f + 2 * TICK, engine.time(), 1e-5);
            assertEquals(engine.time(), GameTime.RealTime(), 1e-5);
            assertEquals(TICK, GameTime.FixedDeltaTime(), 1e-6);
        }
    }

    // The time and the game move as with step; the tasks of the main thread, run by the frames, wait for one
    @Test
    void ticksMoveTheGameWithoutAnyFrame(@TempDir Path game) {
        try (TestEngine engine = MightyTest.headless(config(game)).start()) {
            AtomicInteger tasks = new AtomicInteger();
            engine.run(() -> engine.engine().mainThread().execute(tasks::incrementAndGet));
            engine.ticks(3);
            assertEquals(3 * TICK, engine.time(), 1e-6);
            assertEquals(engine.time(), GameTime.RealTime(), 1e-6);
            assertEquals(TICK, GameTime.DeltaTime(), 1e-6);
            assertEquals(0, tasks.get());

            engine.frames(1);
            assertEquals(3 * TICK, engine.time(), 1e-6);
            assertEquals(1, tasks.get());
        }
    }

    @Test
    void aSecondEngineStartsOnTheThreadAndTheThreadIsGivenBackAtClose(@TempDir Path game) {
        Engine before = Engine.currentOrNull();
        TestEngine first = MightyTest.headless(config(game)).start();
        try (TestEngine second = MightyTest.headless(config(game)).start()) {
            assertNotSame(first.engine(), second.engine());
            assertTrue(second.step(3).execute("kitgame:time").isSuccess());
            assertTrue(first.step().execute("kitgame:time").isSuccess());
        }
        first.close();
        first.close();

        // The engine of the thread is the one before (the engine kept by the @MightySceneTest classes of the run may
        // rest on it); none: no time either. (MainThread.IsMainThread without engine reads the engines of the whole
        // process, which other tests run meanwhile: MainThreadTest of the library checks it)
        assertSame(before, Engine.currentOrNull());
        if (before == null)
            assertThrows(IllegalStateException.class, GameTime::FixedDeltaTime);
    }

    // Two engines at once on two threads (as under the parallel execution of JUnit): each its time, its problems, its
    // folder of the player data
    @Test
    void twoEnginesRunAtOnceOnTwoThreads(@TempDir Path gameA, @TempDir Path gameB) throws Exception {
        CyclicBarrier together = new CyclicBarrier(2);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Future<String> a = threads.submit(() -> runAlongside(gameA, "A", 1, together));
            Future<String> b = threads.submit(() -> runAlongside(gameB, "B", 3, together));
            String folderA = a.get(30, TimeUnit.SECONDS);
            String folderB = b.get(30, TimeUnit.SECONDS);
            assertNotEquals(folderA, folderB);
        } finally {
            threads.shutdownNow();
        }
    }

    // Started, then waits for the other engine to be started too before it acts and before it closes; the folder of its
    // player data
    private static String runAlongside(Path game, String name, float seconds, CyclicBarrier together)
            throws Exception {
        try (TestEngine engine = MightyTest.headless(config(game)).start()) {
            together.await(30, TimeUnit.SECONDS);
            engine.advance(seconds).step();
            assertEquals(Double.toString(engine.time()), engine.execute("kitgame:time").getMessage());
            assertEquals(engine.time(), GameTime.RealTime(), 1e-5);
            Logger.Warn("kit-test", "warning of " + name);
            String folder = engine.playerDataFolder().toString();
            together.await(30, TimeUnit.SECONDS);

            List<String> problems = new ArrayList<>();
            for (LogEntry problem : engine.problems())
                problems.add(problem.message());
            assertEquals(List.of("warning of " + name), problems);
            return folder;
        }
    }

    // Without window, a command that needs one (or GL) answers so: none fails on what the engine lacks
    @Test
    void noCommandFailsWithoutWindow(@TempDir Path game) {
        try (TestEngine engine = MightyTest.headless(config(game)).start()) {
            List<String> failures = new ArrayList<>();
            for (BaseCommand command : engine.engine().commands().getCommands()) {
                // exit stops the engine, wait waits for ticks the test does not run
                String name = command.getName();
                if (name.equals("exit") || name.equals("wait"))
                    continue;
                CommandResult result = engine.execute(name);
                if (result.getMessage() != null && result.getMessage().contains(" failed : "))
                    failures.add(result.getMessage());
            }
            assertEquals(List.of(), failures);

            CommandResult gl = engine.execute("gl");
            assertFalse(gl.isSuccess());
            assertTrue(gl.getMessage().contains(CommandCondition.NO_WINDOW), gl.getMessage());
            assertTrue(engine.execute("stats").isSuccess());
            assertTrue(engine.execute("services").isSuccess());
        }
    }

    // The kit changes the configuration it starts from: a second engine on it is refused with a clear message
    @Test
    void aConfigurationStartsOneEngine(@TempDir Path game, @TempDir Path test) {
        EngineConfig config = config(game);
        MightyTest.headless(config).addSource(test).start().close();
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> MightyTest.headless(config).addSource(test).start());
        assertTrue(error.getMessage().contains("already started"), error.getMessage());

        // The refused engine took no lock: the next one starts
        MightyTest.headless(config(game)).start().close();
    }

    @Test
    void aStepNeedsAStartedEngine(@TempDir Path game) {
        TestEngine engine = MightyTest.headless(config(game));
        assertThrows(IllegalStateException.class, engine::step);
        engine.start();
        assertThrows(IllegalStateException.class, () -> engine.addSource(game));
        engine.close();
        assertThrows(IllegalStateException.class, engine::step);
    }

    // A test interrupted (by JUnit, by its own code) still closes its engine fully: the slow write is done, no problem
    @Test
    void anEngineClosedOnAnInterruptedThreadStillWaitsForItsWrites(@TempDir Path game, @TempDir Path player)
            throws Exception {
        TestEngine engine = MightyTest.headless(config(game).setPlayerDataFolder(player.toString()).setMaxThreads(1))
                .start();
        // Holds the only worker of the engine: the write waits behind it
        CountDownLatch release = new CountDownLatch(1);
        engine.engine().workers().execute(() -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        engine.engine().playerData().write("saves/slot1.json", "{\"count\": 1}");
        Thread releaser = new Thread(() -> {
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            release.countDown();
        });
        releaser.start();

        boolean interruptedAfter;
        try {
            Thread.currentThread().interrupt();
            // Throws if a problem came (a write still not written)
            engine.close();
        } finally {
            // Never leaks to the next test of the thread
            interruptedAfter = Thread.interrupted();
        }
        releaser.join(5_000);

        assertTrue(interruptedAfter);
        assertEquals("{\"count\": 1}", Files.readString(player.resolve("saves/slot1.json")));
    }
}
