package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.achievements.EngineAchievements;
import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.resources.sound.MusicData;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.AchievementsScreen;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoAchievements;
import io.github.mightycode.mightylibdemo.main.DemoInventory;
import io.github.mightycode.mightylibdemo.main.DemoOptions;
import io.github.mightycode.mightylibdemo.scenes.duel.DuelTank;
import io.github.mightycode.mightylibdemo.scenes.resources.LoadingZone;
import io.github.mightycode.mightylibdemo.scenes.saves.AchievementsZone;
import io.github.mightycode.mightylibdemo.scenes.saves.GroundZone;
import io.github.mightycode.mightylibdemo.scenes.sound.MusicZone;
import io.github.mightycode.mightylibdemo.scenes.sound.TravellingMusic;
import io.github.mightycode.mightylibdemo.scenes.windows.WindowsZone;
import org.json.JSONArray;
import org.json.JSONObject;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The scenes of the demo the smoke test (DemoScenesSmokeGLTest) treats in a particular way, each with its reason. A
 * scene without entry is loaded twice with the default steps, strict resources, no input and no problem announced. A
 * scene may have several cases: its default one (no variant, implicit when not declared) and variants, each run as
 * its own test named Scene#variant.
 */
final class SmokeCases {
    static final int DEFAULT_STEPS = 30;

    static final class Case {
        final Class<? extends Scene> type;
        final String reason;
        // Null: the default case of the scene
        String variant;
        int steps = DEFAULT_STEPS;
        String[] args = {};
        boolean lenient;
        boolean demoAssets;
        // Not null: the scene is skipped with this reason (the bug is written in docs/limites.md)
        String knownBug;
        final List<ELogLevel> expectedLevels = new ArrayList<>();
        final List<String> expectedPatterns = new ArrayList<>();
        // After the steps of each loading (simulated inputs, then frames)
        Consumer<SceneRunner> afterSteps;

        private Case(Class<? extends Scene> type, String reason) {
            this.type = type;
            this.reason = reason;
        }

        // Another case of the same scene, run as its own test named Scene#name
        Case variant(String name) {
            variant = name;
            return this;
        }

        Case steps(int steps) {
            this.steps = steps;
            return this;
        }

        Case args(String... args) {
            this.args = args.clone();
            return this;
        }

        // Resources that fail on purpose: a lenient engine, the failures are warnings
        Case lenient() {
            lenient = true;
            return this;
        }

        // Needs the demonstration pack (python tools/demo_assets.py)
        Case demoAssets() {
            demoAssets = true;
            return this;
        }

        Case expect(ELogLevel level, String regex) {
            expectedLevels.add(level);
            expectedPatterns.add(regex);
            return this;
        }

        Case afterSteps(Consumer<SceneRunner> inputs) {
            afterSteps = inputs;
            return this;
        }

        Case knownBug(String bug) {
            knownBug = bug;
            return this;
        }
    }

    private static Case scene(Class<? extends Scene> type, String reason) {
        return new Case(type, reason);
    }

    // Time given to the zone loading of Resources2D: pictures made on the workers, then sent by strips
    private static final long LOADING_TIMEOUT_NANOS = 30_000_000_000L;

    // More than the countdown of Duel2D and the way of a shell
    private static final int DUEL_STEPS = 1000;

    static final List<Case> ALL = List.of(
            scene(Resources2D.class, "L loads big textures while the scene runs, P preloads Sprites2D, then Enter "
                    + "switches to it with the textures still loaded: the change of a preloaded scene")
                    .afterSteps(runner -> {
                        runner.key(GLFW.GLFW_KEY_L, 1).frames(2);
                        long end = System.nanoTime() + LOADING_TIMEOUT_NANOS;
                        while (LoadedTextures(runner) < LoadingZone.TEXTURE_COUNT && System.nanoTime() - end < 0)
                            runner.frames(1);
                        assertEquals(LoadingZone.TEXTURE_COUNT, LoadedTextures(runner),
                                "Textures of the zone loading on the GPU");
                        runner.key(GLFW.GLFW_KEY_P, 1).frames(2).untilLoaded().frames(2)
                                .press(ActionId.ENTER, 1).frames(2).untilLoaded().frames(5);
                        assertEquals(Sprites2D.class, runner.scene().getClass());
                    }),
            scene(Resources2D.class, "L, L, L two frames apart: the pictures of a removed request arrive late and "
                    + "are dropped, then the scene is left with pictures still on the workers or textures still sent")
                    .variant("loading")
                    .afterSteps(runner -> runner.key(GLFW.GLFW_KEY_L, 1).frames(2).key(GLFW.GLFW_KEY_L, 1).frames(2)
                            .key(GLFW.GLFW_KEY_L, 1).frames(2)),
            scene(Resources2D.class, "B creates the resources of the fallbacks zone, which fail on purpose; B "
                    + "removes them, B creates them again; B, B two frames apart remove and create them while they "
                    + "are read, then they leave with the scene")
                    .variant("fallbacks").lenient()
                    .afterSteps(runner -> runner.key(GLFW.GLFW_KEY_B, 1).frames(2).untilLoaded().frames(5)
                            .key(GLFW.GLFW_KEY_B, 1).frames(3).key(GLFW.GLFW_KEY_B, 1).frames(2)
                            .key(GLFW.GLFW_KEY_B, 1).frames(2).key(GLFW.GLFW_KEY_B, 1).frames(2).untilLoaded()
                            .frames(5)),
            scene(Windows2D.class, "Its windows open on keys: the tool window (T), a second context (C) and the"
                    + " modal dialog (M), closed with the scene (windows and contexts are in the leak check)")
                    .afterSteps(runner -> {
                        runner.key(WindowsZone.TOOLS, 1).frames(2).key(WindowsZone.CONTEXT, 1).frames(2)
                                .key(WindowsZone.DIALOG, 1).frames(5);
                        JSONArray contexts = runner.execute("windows").getData().getJSONArray("contexts");
                        assertEquals(2, contexts.length(), contexts::toString);
                        assertEquals(3, contexts.getJSONObject(0).getJSONArray("windows").length(), contexts::toString);
                    }),
            scene(Duel2D.class, "Two halves of the keyboard join and both fire: the scene is left while the burst of a "
                    + "hit plays, its drawing freed with the world")
                    .variant("players")
                    .afterSteps(runner -> {
                        runner.key(GLFW.GLFW_KEY_SPACE, 1).frames(2).key(GLFW.GLFW_KEY_ENTER, 1).frames(2);
                        Duel2D duel = (Duel2D) runner.scene();
                        runner.keyHold(GLFW.GLFW_KEY_SPACE).keyHold(GLFW.GLFW_KEY_ENTER);
                        for (int i = 0; i < DUEL_STEPS && duel.level().tank(0).lives() == DuelTank.LIVES; ++i)
                            runner.frames(1);
                        // Both tanks, the shells shot since, the bursts of the two hits
                        assertEquals(2, duel.level().world().entities().stream()
                                .filter(entity -> entity.component(AnimationComponent.class) != null).count());
                        runner.releaseInputs();
                    }),
            scene(Sound2D.class, "The music in layers (Y), its other mix (X), then the one made by the code in a fade "
                    + "over the first one: both play when the scene leaves, and go with it")
                    .variant("music")
                    .afterSteps(runner -> {
                        runner.key(MusicZone.NEXT, 1).frames(5).key(MusicZone.MIX, 1).frames(5);
                        JSONObject music = runner.execute("music").getData();
                        assertEquals("cave", music.getString("current"));
                        assertEquals("combat", music.getString("mix"));
                        runner.key(MusicZone.NEXT, 1).untilLoaded().frames(5);
                        music = runner.execute("music").getData();
                        assertEquals(2, music.getJSONArray("musics").length(), music::toString);
                    }),
            scene(SaveSlots2D.class, "A slot written, damaged, found in its copy, then of a later version: refused until "
                    + "it is emptied")
                    .variant("slots")
                    .afterSteps(runner -> {
                        GameSaves saves = runner.engine().engine().saves();
                        runner.key(GLFW.GLFW_KEY_2, 1).frames(2);
                        assertEquals("slot2", saves.currentSlot());
                        // Two tiles dug, one filled again: the ground is in the save as the counter
                        GroundZone ground = ((SaveSlots2D) runner.scene()).ground();
                        // Drawn where it is clicked: the first two tiles of the row are alike until one is dug
                        assertEquals(GroundColor(runner, ground, 4), GroundColor(runner, ground, 5));
                        ClickGround(runner, ground, 4);
                        assertNotEquals(GroundColor(runner, ground, 4), GroundColor(runner, ground, 5));
                        ClickGround(runner, ground, 5);
                        assertEquals(2, ground.dug());
                        ClickGround(runner, ground, 5);
                        assertEquals(1, ground.dug(), ground::state);
                        for (int i = 0; i < 2; ++i) {
                            runner.key(GLFW.GLFW_KEY_KP_ADD, 1).frames(2).key(GLFW.GLFW_KEY_F5, 1).frames(2);
                            // One still waiting would be replaced by the next, without a copy
                            WaitForSlots(runner, (SaveSlots2D) runner.scene());
                        }
                        runner.key(GLFW.GLFW_KEY_F8, 1).frames(2).key(GLFW.GLFW_KEY_F9, 1).frames(2);
                        assertEquals(1, saves.current().section("demo").values().getInt("count", 0), "the copy");
                        assertEquals(1, ground.dug(), "dug in the file");
                        runner.key(GLFW.GLFW_KEY_1, 1).frames(2);
                        assertEquals(0, ground.dug(), "the ground of another slot");
                        runner.key(GLFW.GLFW_KEY_2, 1).frames(2);
                        assertEquals(1, ground.dug());
                        // The square is in the save: put in it by the scene at each write
                        assertTrue(saves.current().section("demo").values().has("x"));
                        runner.key(GLFW.GLFW_KEY_F5, 1).frames(2).key(GLFW.GLFW_KEY_F4, 1).frames(2)
                                .key(GLFW.GLFW_KEY_F9, 1).frames(2);
                        assertFalse(saves.hasCurrent(), "a later version: not played");
                        runner.key(GLFW.GLFW_KEY_DELETE, 1).frames(2);
                        assertEquals(0, saves.current().section("demo").values().getInt("count", 0));
                    }),
            scene(SaveSlots2D.class, "The summaries of the slots, then the save of the exit, the last one written, "
                    + "played again in its slot and deleted with it")
                    .variant("continue")
                    .afterSteps(runner -> {
                        GameSaves saves = runner.engine().engine().saves();
                        runner.key(GLFW.GLFW_KEY_1, 1).frames(2).key(GLFW.GLFW_KEY_DELETE, 1).frames(2);
                        runner.key(GLFW.GLFW_KEY_KP_ADD, 1).frames(2);
                        runner.engine().supply(saves::write).join();
                        runner.key(GLFW.GLFW_KEY_KP_ADD, 1).frames(2).key(GLFW.GLFW_KEY_F6, 1).frames(2);
                        assertEquals(SaveSlots2D.EXIT_SLOT, saves.exitSlot());
                        // What the exit of the game writes
                        runner.engine().supply(() -> saves.writeCopy(SaveSlots2D.EXIT_SLOT, true)).join();

                        runner.key(GLFW.GLFW_KEY_2, 1).frames(2);
                        assertEquals("slot2", saves.currentSlot());
                        SaveSlots2D scene = (SaveSlots2D) runner.scene();
                        WaitForSlots(runner, scene);
                        assertTrue(scene.shown().contains("auto : ") && scene.shown().contains(", counter 2"),
                                scene::shown);
                        assertTrue(scene.shown().contains(", counter 1"), scene::shown);

                        runner.key(SaveSlots2D.CONTINUE, 1).frames(2);
                        assertEquals("slot1", saves.currentSlot(), scene::shown);
                        assertEquals(2, saves.current().section("demo").values().getInt("count", 0));
                        assertTrue(saves.current().summary().playTime() > 0);
                        WaitForSlots(runner, scene);

                        // Written without the scene, as by the command: seen all the same
                        runner.key(GLFW.GLFW_KEY_KP_ADD, 1).frames(2);
                        runner.engine().supply(saves::write).join();
                        runner.key(SaveSlots2D.CONTINUE, 1).frames(2);
                        assertEquals(3, saves.current().section("demo").values().getInt("count", 0), scene::shown);
                        WaitForSlots(runner, scene);
                        runner.key(GLFW.GLFW_KEY_DELETE, 1).frames(2);
                        assertFalse(saves.exists(SaveSlots2D.EXIT_SLOT));
                    }),
            scene(SaveSlots2D.class, "The achievements of the demo: unlocked, counted, told, suspended, then listed over "
                    + "the scene")
                    .variant("achievements")
                    .afterSteps(runner -> {
                        EngineAchievements achievements = runner.engine().engine().achievements();
                        assertTrue(runner.execute("achievement reset --all").isSuccess());
                        AchievementsZone zone = ((SaveSlots2D) runner.scene()).achievements();
                        for (int i = 0; i < 5; ++i)
                            runner.key(SaveSlots2D.JUMP, 1).frames(2);
                        assertTrue(achievements.isUnlocked(DemoAchievements.FIRST_JUMP));
                        assertTrue(achievements.isUnlocked(DemoAchievements.JUMPS_5));
                        runner.key(SaveSlots2D.SUSPEND, 1).frames(2).key(SaveSlots2D.JUMP, 1).frames(2);
                        runner.engine().run(() -> zone.tell(6));
                        assertEquals(5, achievements.value(DemoAchievements.JUMPS), zone::state);
                        assertFalse(achievements.isUnlocked(DemoAchievements.LUCKY));
                        runner.key(SaveSlots2D.SUSPEND, 1).frames(2);
                        runner.engine().run(() -> zone.tell(6));
                        assertTrue(achievements.isUnlocked(DemoAchievements.LUCKY));
                        assertFalse(achievements.isUnlocked(DemoAchievements.UNLUCKY));

                        runner.key(SaveSlots2D.LIST, 1).frames(3);
                        assertInstanceOf(AchievementsScreen.class, runner.scene().screens().top());
                        // For the list, not for the scene
                        runner.key(SaveSlots2D.JUMP, 1).frames(2).key(GLFW.GLFW_KEY_ESCAPE, 1).frames(3);
                        assertEquals(5, achievements.value(DemoAchievements.JUMPS));
                        assertInstanceOf(SaveSlots2D.class, runner.scene());
                        assertTrue(runner.scene().screens().isEmpty());
                    }),
            scene(SaveSlots2D.class, "A slot of the version 1 converted, its original kept then put back, and a save of "
                    + "the next version refused")
                    .variant("versions")
                    .afterSteps(runner -> {
                        GameSaves saves = runner.engine().engine().saves();
                        runner.key(GLFW.GLFW_KEY_3, 1).frames(2);
                        for (int i = 0; i < 2; ++i)
                            runner.key(SaveSlots2D.ADD_ITEM, 1).frames(2);
                        String items = saves.current().get(DemoInventory.SAVED).toString();
                        runner.engine().supply(saves::write).join();

                        runner.key(SaveSlots2D.OLD_VERSION, 1).frames(2).key(GLFW.GLFW_KEY_F9, 1).frames(2);
                        assertEquals(items, saves.current().get(DemoInventory.SAVED).toString());
                        assertFalse(saves.hasOriginal("slot3"), "nothing written yet");
                        runner.key(GLFW.GLFW_KEY_F5, 1).frames(2);
                        assertTrue(saves.hasOriginal("slot3"));
                        runner.key(SaveSlots2D.RESTORE, 1).frames(2);
                        assertFalse(saves.hasCurrent());
                        runner.key(GLFW.GLFW_KEY_F9, 1).frames(2);
                        assertEquals(items, saves.current().get(DemoInventory.SAVED).toString());

                        runner.key(SaveSlots2D.LATER_VERSION, 1).frames(2).key(GLFW.GLFW_KEY_F9, 1).frames(2);
                        assertFalse(saves.hasCurrent(), "the next version: not played");
                        runner.key(GLFW.GLFW_KEY_DELETE, 1).frames(2);
                        assertEquals("empty", saves.current().get(DemoInventory.SAVED).toString());
                        assertFalse(saves.hasOriginal("slot3"));
                    }),
            scene(SaveSlots2D.class, "The options changed by the keys once their zone is gone to, moved by the command, "
                    + "then given back their defaults")
                    .variant("options")
                    .afterSteps(runner -> {
                        EngineOptions options = runner.engine().engine().options();
                        runner.execute("zone options");
                        // The check box, the first widget, is selected
                        runner.frames(2).key(GLFW.GLFW_KEY_ENTER, 1).frames(2);
                        assertFalse(options.get(DemoOptions.SUBTITLES));
                        // The others have no effect without them: skipped
                        runner.key(GLFW.GLFW_KEY_ENTER, 1).frames(2).key(GLFW.GLFW_KEY_DOWN, 1).frames(2).key(GLFW.GLFW_KEY_RIGHT, 1).frames(2);
                        assertEquals(DemoOptions.SUBTITLE_SIZE.defaultValue() + 1, options.get(DemoOptions.SUBTITLE_SIZE));
                        runner.execute("option set demo:subtitles.color yellow");
                        runner.frames(2);
                        options.resetPage(DemoOptions.SUBTITLES_PAGE);
                        runner.frames(2);
                        assertTrue(options.isDefault(DemoOptions.SUBTITLE_COLOR));
                    }),
            scene(GUIWidgets2D.class, "The options of the player opened from the zone screens, on the screen of the "
                    + "engine: from a page to the next one, one of the demo changed, then back to the menu")
                    .variant("options")
                    .afterSteps(runner -> {
                        EngineOptions options = runner.engine().engine().options();
                        runner.execute("zone screens");
                        // The first button, then the second entry of its menu
                        runner.frames(2).key(GLFW.GLFW_KEY_ENTER, 1).frames(2).key(GLFW.GLFW_KEY_DOWN, 1).frames(2)
                                .key(GLFW.GLFW_KEY_ENTER, 1).frames(2);
                        OptionsScreen screen = assertInstanceOf(OptionsScreen.class, runner.scene().screens().top());
                        int turned = 0;
                        while (!screen.page().equals(DemoOptions.SUBTITLES_PAGE)) {
                            assertTrue(++turned < options.pages().size(), "no page of the demo");
                            runner.key(GLFW.GLFW_KEY_PAGE_DOWN, 1).frames(2);
                        }
                        runner.key(GLFW.GLFW_KEY_ENTER, 1).frames(2);
                        assertFalse(options.get(DemoOptions.SUBTITLES));
                        options.resetPage(DemoOptions.SUBTITLES_PAGE);
                        runner.key(GLFW.GLFW_KEY_ESCAPE, 1).frames(2);
                        assertInstanceOf(MenuScreen.class, runner.scene().screens().top());
                        runner.scene().screens().closeAll();
                        runner.frames(2);
                    }),
            scene(SoundMap2D.class, "F goes to Sound2D and F comes back: the music goes on at its place without a cut; "
                    + "then the menu, silent. The mood changes, the character walks, each listener")
                    .variant("travel")
                    .afterSteps(runner -> {
                        runner.key(SoundMap2D.MOOD, 1).frames(5).key(SoundMap2D.LISTENER, 1).frames(5)
                                .key(SoundMap2D.LISTENER, 1).frames(5).key(SoundMap2D.DRAWING, 1).frames(5)
                                .key(SoundMap2D.WALK_RIGHT, 5).frames(5);
                        double position = MusicPosition(runner, "combat");
                        runner.key(SoundMap2D.OTHER_SCENE, 1).frames(2).untilLoaded().frames(5);
                        assertInstanceOf(Sound2D.class, runner.scene(), () -> runner.scene().toString());
                        double other = MusicPosition(runner, "combat");
                        assertTrue(other > position, position + " then " + other);
                        runner.key(SoundMap2D.OTHER_SCENE, 1).frames(2).untilLoaded().frames(5);
                        assertInstanceOf(SoundMap2D.class, runner.scene(), () -> runner.scene().toString());
                        double back = MusicPosition(runner, "combat");
                        assertTrue(back > other, other + " then " + back);
                        runner.press(ActionId.ESCAPE, 1).frames(2).untilLoaded().frames(2);
                        assertInstanceOf(Menu2D.class, runner.scene(), () -> runner.scene().toString());
                        JSONObject music = runner.execute("music").getData();
                        assertTrue(music.isNull("current"), music::toString);
                    }),
            scene(Sound2D.class, "The music made by the code goes on in SoundMap2D (F), its data with it; ESCAPE while "
                    + "Sound2D loads on the way back: the menu, silent, that data gone")
                    .variant("travel")
                    .afterSteps(runner -> {
                        runner.key(MusicZone.NEXT, 1).frames(5).key(MusicZone.NEXT, 1).untilLoaded().frames(5);
                        runner.key(SoundMap2D.OTHER_SCENE, 1).frames(2).untilLoaded().frames(5);
                        assertInstanceOf(SoundMap2D.class, runner.scene(), () -> runner.scene().toString());
                        JSONObject music = runner.execute("music").getData();
                        assertEquals(TravellingMusic.GENERATED, music.getString("current"));

                        runner.key(SoundMap2D.OTHER_SCENE, 1).frames(1).press(ActionId.ESCAPE, 1).frames(1);
                        assertInstanceOf(Sound2D.class, runner.scene(), () -> runner.scene().toString());
                        // Added by its launch
                        assertFalse(runner.execute("zone").isSuccess(), "Sound2D is launched already");
                        assertEquals(TravellingMusic.GENERATED,
                                runner.execute("music").getData().getString("current"));
                        runner.untilLoaded().frames(2);
                        assertInstanceOf(Menu2D.class, runner.scene(), () -> runner.scene().toString());
                        music = runner.execute("music").getData();
                        assertTrue(music.isNull("current"), music::toString);
                        assertFalse(runner.scene().engine().resources().isExistingResource(MusicData.class,
                                TravellingMusic.GENERATED));
                    }),
            scene(Scene3D.class, "Draws the backpack model of the demonstration pack (python tools/demo_assets.py); "
                    + "goes to the zone lights, splits the view in linear and gamma (the mode of the view is given "
                    + "back after the split drawing), goes to the next zone, joins the view again")
                    .demoAssets()
                    .afterSteps(runner -> {
                        assertTrue(runner.execute("zone lights").isSuccess());
                        runner.press(ActionId.SPLIT_VIEW, 1).frames(3);
                        assertEquals("linear", runner.execute("colorspace").getData().getString("view"));
                        runner.press(ActionId.ZONE_NEXT, 1).frames(2).press(ActionId.SPLIT_VIEW, 1).frames(2);
                        assertEquals("models", runner.execute("zone").getData().getString("current"));
                    })
    );

    private SmokeCases() {}

    private static int LoadedTextures(SceneRunner runner) {
        return ((Resources2D) runner.scene()).loadedTextures();
    }

    private static int GroundColor(SceneRunner runner, GroundZone ground, int column) {
        float[] center = ground.centerOf(column, 1);
        return runner.capture().rgb(Math.round(center[0]), Math.round(center[1]));
    }

    private static void ClickGround(SceneRunner runner, GroundZone ground, int column) {
        float[] center = ground.centerOf(column, 1);
        runner.click(GLFW.GLFW_MOUSE_BUTTON_LEFT, center[0], center[1]).frames(2);
    }

    // The workers read the slots again after each operation
    private static void WaitForSlots(SceneRunner runner, SaveSlots2D scene) {
        long end = System.nanoTime() + LOADING_TIMEOUT_NANOS;
        while (scene.isReadingSlots() && System.nanoTime() - end < 0)
            runner.frames(1);
        assertFalse(scene.isReadingSlots(), "the slots are never read");
        runner.frames(1);
    }

    // The place of the music in layers, whose mix is this one
    private static double MusicPosition(SceneRunner runner, String mix) {
        JSONObject music = runner.execute("music").getData();
        assertEquals("cave", music.getString("current"));
        assertEquals(mix, music.getString("mix"));
        return music.getDouble("position");
    }

    /** The cases of the scene, its default one first (declared, or implicit with an empty reason). */
    static List<Case> of(Class<? extends Scene> type) {
        List<Case> cases = new ArrayList<>();
        for (Case smokeCase : ALL) {
            if (smokeCase.type == type) {
                if (smokeCase.variant == null)
                    cases.add(0, smokeCase);
                else
                    cases.add(smokeCase);
            }
        }
        if (cases.isEmpty() || cases.get(0).variant != null)
            cases.add(0, new Case(type, ""));
        return cases;
    }

    /** The name of the test of the case: the relative name of its scene, then #variant for a variant. */
    static String NameOf(Case smokeCase) {
        String scene = DemoScenes.RelativeName(smokeCase.type);
        return smokeCase.variant == null ? scene : scene + VARIANT_SEPARATOR + smokeCase.variant;
    }

    static final char VARIANT_SEPARATOR = '#';
}
