package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.test.KeptEngineClosed;
import org.json.JSONObject;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.api.parallel.Isolated;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

// The save played and the scenes, by the real loop (MainLoop.run): Scene.onSaving from the end of launch to the end of
// unload, the write on exit while the scene is whole, never after an exception of a step
@Tag("gl")
@ExtendWith(KeptEngineClosed.class)
// As TwoEnginesWindowedGLTest: its windows on the thread of GLFW, its engine alone
@Isolated
@Execution(ExecutionMode.SAME_THREAD)
class SaveOnExitGLTest {
    private static final int EXIT = 7;

    @TempDir
    Path player;

    private final List<String> events = new ArrayList<>();

    // Keeps its position in the save; each hook runs the code of the test, if any
    private final class SavingScene extends Scene {
        float x = 1;
        Consumer<SavingScene> onLaunch = scene -> {};
        Consumer<SavingScene> onUpdate = SavingScene::exit;
        Consumer<SavingScene> onUnload = scene -> {};
        Consumer<SavingScene> onRelease = scene -> {};

        SavedValues values() {
            return engine().saves().current().section("game").values();
        }

        void exit() {
            sceneManager().exit(EXIT);
        }

        void write() {
            CompletableFuture<Void> ignored = engine().saves().write();
        }

        @Override
        public void launch(String[] args) {
            engine().saves().setWriteOnExit(true).create("slot1");
            onLaunch.accept(this);
        }

        @Override
        public void update() {
            super.update();
            x = 2;
            onUpdate.accept(this);
        }

        @Override
        public void onSaving(GameSave save) {
            events.add("scene saving");
            assertTrue(isLaunched());
            save.section("game").values().setFloat("x", x);
        }

        @Override
        public void unload() {
            events.add("unload");
            onUnload.accept(this);
            super.unload();
        }

        @Override
        public void release() {
            onRelease.accept(this);
        }
    }

    private int run(Consumer<SavingScene> prepare) {
        EngineConfig config = new EngineConfig()
                .setProjectName("save on exit")
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                .setPlayerDataFolder(player.toString())
                .setLogFile(false)
                .setDisplay(new DisplaySettings(EWindowMode.WINDOWED).setVsync(false))
                .setStartScene(() -> {
                    SavingScene scene = new SavingScene();
                    prepare.accept(scene);
                    return scene;
                })
                .addPlugin(new IPlugin() {
                    @Override
                    public String namespace() { return "test"; }

                    @Override
                    public void register(EngineRegistry registry) {
                        registry.lifecycle().onSaving(save -> events.add("plugin saving"))
                                .onShutdown(() -> events.add("shutdown"));
                    }
                });
        Engine engine = new Engine(config);
        engine.setUnderTest(false);
        engine.setHiddenWindows(true);
        engine.setRealDevicesIgnored(true);
        return MainLoop.run(engine);
    }

    private SavedValues saved() throws IOException {
        JSONObject json = new JSONObject(Files.readString(player.resolve("saves/slot1.json")));
        return GameSave.FromJson(json).section("game").values();
    }

    @Test
    void theSceneIsStillWholeWhenTheExitWrites() throws IOException {
        assertEquals(EXIT, run(scene -> {}));
        assertEquals(List.of("scene saving", "plugin saving", "shutdown", "unload"), events);
        assertEquals(2f, saved().getFloat("x", 0));
    }

    // What a script keeps when its entity is removed: the write of the unload is the last one
    @Test
    void theWriteOfTheUnloadTakesThePlaceOfTheOneOfTheExit() throws IOException {
        assertEquals(EXIT, run(scene -> scene.onUnload = each -> {
            each.values().setBool("removed", true);
            each.write();
        }));
        assertEquals(List.of("scene saving", "plugin saving", "shutdown", "unload", "scene saving", "plugin saving"),
                events);
        assertTrue(saved().getBool("removed", false));
    }

    @Test
    void nothingIsWrittenAfterAnExceptionOfAStep() {
        assertEquals(ListError.UNCAUGHT_EXCEPTION, run(scene -> {
            scene.onUpdate = each -> {
                throw new IllegalStateException("broken on purpose (test)");
            };
            scene.onUnload = SavingScene::write;
        }));
        assertEquals(List.of("shutdown", "unload"), events);
        assertFalse(Files.exists(player.resolve("saves/slot1.json")));
    }

    // Its objects do not exist yet, or no more: only the plugins complete the save
    @Test
    void aSceneNotLaunchedOrUnloadedIsNotAsked() {
        assertEquals(EXIT, run(scene -> {
            scene.onLaunch = SavingScene::write;
            scene.onUpdate = each -> {
                each.engine().saves().setWriteOnExit(false);
                each.exit();
            };
            scene.onRelease = SavingScene::write;
        }));
        assertEquals(List.of("plugin saving", "shutdown", "unload", "plugin saving"), events);
    }
}
