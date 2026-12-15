package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.TemplateSceneLoading;
import io.github.mightycode.mightylibdemo.scenes.loadingScenes.LoadingSceneImplementation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

// Every scene of the demo is registered (DemoScenes), under the identifier the scripts and the docs use, with a
// group and a kind; one scene per group and kind unless a reason is written here
class DemoScenesTest {
    private static final String MODULE = "demo/";

    // The scenes that stay next to the scene of their group and kind: relative class name -> why it is not a zone
    // of that scene (too big, too different). A scene renamed is renamed here too.
    private static final Map<String, String> SEPARATE = separateScenes();

    private static Map<String, String> separateScenes() {
        Map<String, String> separate = new TreeMap<>();
        separate.put("EntitiesScene2D", "The sample game written in Java, next to LuaPlatformer2D written in Lua: "
                + "the same entities from each language.");
        separate.put("PhysicsCratesScene", "Replays the scenario of the acceptance test of the physics, then a "
                + "sandbox of edited tiles, in a window of 480 x 270 pixels under a follow camera: not a world of "
                + "zones.");
        separate.put("SharedMaterial2D", "Materials, custom renderers and defines of shaders: what is under the "
                + "renderers, too much for the scene of the sprites, the texts and the tile maps.");
        separate.put("RopeSimulation2D", "A simulation played with the mouse, 540 lines: a toy of its own, not a "
                + "bench of the shapes.");
        separate.put("Tweaks2D", "The tweaks, their file and their inspector window: a system of its own, too big "
                + "for a zone of the development tools.");
        separate.put("GamepadFeatures2D", "A fixed interface per gamepad (capabilities, rumble, sensors, light, "
                + "touchpad) that needs a gamepad: too big for the bench of the keyboard and the actions.");
        separate.put("SoundFormatsScene", "A scene to listen to (formats, positional sound), apart from the "
                + "widgets to look at.");
        separate.put("SaveSlotsScene2D", "Writes the save slots in the folder of the player, with a fixed "
                + "interface: not a zone of the resources read.");
        separate.put("NetworkScene2D", "Opens a TCP server and its client: sockets the scene of the windows and "
                + "the one of the services must not open.");
        separate.put("LuaScripts2D", "The script service (require, functions of Java, errors, budget, memory): a "
                + "system of its own, with its test.");
        separate.put("CollisionGridScene2D", "A grid of obstacles tested near the mouse: nothing shared with the "
                + "graphs of the pathfinding.");
        separate.put("WaveFunctionCollapse2D", "A map generated from the rules of a tile set: nothing shared with "
                + "the graphs of the pathfinding.");
        separate.put("Game3D2D", "A 2D animation in a 3D scene, where both pipelines meet: apart from the scene "
                + "of the 3D lighting.");
        separate.put("TerrainGeneration3D", "A generated terrain with its own mesh, an algorithm shown in 3D: "
                + "apart from the scene of the 3D lighting.");
        return separate;
    }

    // The objectives of docs/current.md (big point "Demo: scenes grouped by theme") that merge, remove or rename
    // scenes
    private static final String REMOVALS_AND_RENAMES = "Suppressions et renommages";
    private static final String DEV_TOOLS = "Outils de développement";
    private static final String INPUT_AND_GUI = "Entrées et interface";
    private static final String RESOURCES_AND_LOADING = "Ressources et chargement";
    private static final String WINDOWS_SERVICES_GRAPHS = "Fenêtres, services, graphes";
    private static final String RENDERING_2D = "Rendu 2D";
    private static final String VECTOR = "Vecteurs";
    private static final String PHYSICS_AND_JAVA_GAME = "Physique et jeu Java";
    private static final String LUA_GAME = "Jeu Lua";
    private static final String RENDERING_3D = "3D";

    // The scenes an objective of docs/current.md still has to merge into another, remove or rename: relative class
    // name -> its objective. They are left out of the rules below (one scene per group and kind, name); each
    // objective removes its lines, and the big point is over when the table is empty.
    private static final Map<String, String> PENDING = pendingScenes();

    private static void pending(Map<String, String> pending, String objective, String... scenes) {
        for (String scene : scenes)
            assertNull(pending.put(scene, objective), scene + " is pending twice");
    }

    private static Map<String, String> pendingScenes() {
        Map<String, String> pending = new TreeMap<>();
        pending(pending, REMOVALS_AND_RENAMES,
                // Removed
                "WorldUnits2D", "TileMapReferences2D", "ColorSpaceSplit2D", "DocumentationScene",
                // Renamed: Menu2D, SaveSlots2D, Network2D, CollisionGrid2D, Animations2D
                "MenuScene", "SaveSlotsScene2D", "NetworkScene2D", "CollisionGridScene2D", "AnimationEvents2D");
        pending(pending, DEV_TOOLS,
                // DevTools2D
                "CommandsScene2D", "ConsoleFeedScene", "SceneArguments2D", "DebugDrawing2D", "ScreenshotScene2D",
                // Into Tweaks2D
                "TweakInspector2D");
        pending(pending, INPUT_AND_GUI,
                // Inputs2D
                "InputSimulationScene", "KeyboardLayoutScene",
                // Gamepads2D (GamepadScene removed, its four players a zone)
                "GamepadFeatures2D", "GamepadScene",
                // GUIWidgets2D
                "GUIWidgetsScene", "TextFieldScene2D",
                // Sound2D
                "SoundFormatsScene");
        pending(pending, RESOURCES_AND_LOADING,
                // Resources2D
                "FallbackScene", "LayeredTexture2D", "ResourceSourcesScene2D",
                // Loading2D
                "GLLoading", "PreloadScene");
        pending(pending, WINDOWS_SERVICES_GRAPHS,
                // Windows2D
                "DisplayModesScene", "MultiWindowScene", "TwoEnginesScene",
                // Services2D
                "EngineServices2D", "DiscordPresence2D",
                // Pathfinding2D
                "PathfindingScene2D", "ReducedGraphScene2D");
        pending(pending, RENDERING_2D,
                // Sprites2D
                "Scene2D", "BatchRenderers2D", "TextPaddingScene",
                // Materials2D
                "SharedMaterial2D", "CustomRenderer2D", "ShaderDefines2D",
                // Stress2D
                "BatchStress2D", "ViewCulling2D");
        pending(pending, VECTOR,
                // Into VectorShapes2D
                "VectorPaths2D",
                // SVG2D
                "SVGScene");
        pending(pending, PHYSICS_AND_JAVA_GAME,
                // PhysicsCrates2D
                "PhysicsCratesScene", "PixelPerfect2D",
                // The game of Java
                "EntitiesScene2D", "TiledMapScene2D");
        pending(pending, LUA_GAME,
                // Into LuaPlatformer2D
                "Combat2D", "GameTime2D");
        pending(pending, RENDERING_3D,
                // Into Scene3D
                "Scene3DBis", "ColorSpaceSplit3D");
        return pending;
    }

    private static String nameOf(DemoScenes.Entry<?> entry) {
        return DemoScenes.RelativeName(entry.type());
    }

    private static Set<String> registeredNames() {
        return DemoScenes.ALL.stream().map(DemoScenesTest::nameOf).collect(Collectors.toSet());
    }

    private static Path scenesRoot() {
        // The tests run from the folder of the module, SceneHistory from the root of the repository
        assertTrue(SceneHistory.SCENES_DIRECTORY.startsWith(MODULE), SceneHistory.SCENES_DIRECTORY);
        return Paths.get(SceneHistory.SCENES_DIRECTORY.substring(MODULE.length()));
    }

    private static List<Path> sceneSources(Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(file -> file.toString().endsWith(".java")).collect(Collectors.toList());
        }
    }

    // The concrete scenes of the sources of the demo, loading screens excepted (reflection is fine in a test)
    private static Set<Class<?>> sceneClasses() throws IOException {
        Path root = scenesRoot();
        String scenesPackage = DemoScenes.class.getPackageName();
        Set<Class<?>> scenes = new HashSet<>();

        for (Path source : sceneSources(root)) {
            String relative = root.relativize(source).toString().replace('\\', '/');
            String className = scenesPackage + "." + relative.substring(0, relative.length() - ".java".length())
                    .replace('/', '.');
            Class<?> type;
            try {
                type = Class.forName(className, false, DemoScenesTest.class.getClassLoader());
            } catch (ClassNotFoundException e) {
                throw new AssertionError("No class for " + source, e);
            }

            if (Scene.class.isAssignableFrom(type) && !TemplateSceneLoading.class.isAssignableFrom(type)
                    && !Modifier.isAbstract(type.getModifiers()))
                scenes.add(type);
        }

        return scenes;
    }

    @Test
    void everySceneOfTheDemoIsRegistered() throws IOException {
        Set<Class<?>> registered = DemoScenes.ALL.stream().map(DemoScenes.Entry::type).collect(Collectors.toSet());
        Set<String> missing = new TreeSet<>();
        for (Class<?> type : sceneClasses()) {
            if (!registered.contains(type))
                missing.add(type.getSimpleName());
        }

        assertTrue(missing.isEmpty(), "Scenes to add to DemoScenes: " + missing);
        assertEquals(DemoScenes.ALL.size(), registered.size(), "A scene is listed twice in DemoScenes");
    }

    // The relative class name in lower case: "scene Scene2D" and "scene sub.MyScene" work (a class of a sub-package)
    @Test
    void identifierIsTheRelativeClassName() {
        assertEquals("demo:scene2d", DemoScenes.IdOf(Scene2D.class).toString());
        assertEquals("demo:loadingscenes.loadingsceneimplementation",
                DemoScenes.IdOf(LoadingSceneImplementation.class).toString());
        assertEquals("loadingScenes.LoadingSceneImplementation",
                DemoScenes.RelativeName(LoadingSceneImplementation.class));
        assertEquals(String.class.getName(), DemoScenes.RelativeName(String.class));
    }

    // A letter alone (but the article A), a function key, a named key, or the list of the commands
    private static final Pattern KEY_OR_COMMAND = Pattern.compile("\\b[B-Z]\\b|\\bF\\d{1,2}\\b"
            + "|\\b(Tab|TAB|Space|SPACE|Esc|ESC|Escape|ESCAPE|Enter|ENTER|Shift|Ctrl|Alt|Delete|WASD|ZQSD|Page Up"
            + "|Page Down)\\b|Commands?:");
    private static final Pattern SENTENCE_END = Pattern.compile("[.!?](?=\\s|$)");

    // What the scene shows, in two sentences and MAX_DESCRIPTION characters at most: the menu and the manual list
    // them. Its keys and its commands are in its help panel (DemoHelp).
    @Test
    void descriptionsAreShortAndNameNoKeyNorCommand() {
        Set<String> wrong = new TreeSet<>();
        for (DemoScenes.Entry<?> entry : DemoScenes.ALL) {
            String description = entry.description();
            String name = nameOf(entry);
            assertFalse(description.isEmpty(), name);
            if (description.length() > DemoScenes.MAX_DESCRIPTION)
                wrong.add(name + ": " + description.length() + " characters");

            // "LeftUp, Up, None...": an ellipsis ends no sentence
            long sentences = SENTENCE_END.matcher(description.replace("...", "")).results().count();
            if (sentences > 2)
                wrong.add(name + ": " + sentences + " sentences");

            Matcher key = KEY_OR_COMMAND.matcher(description);
            if (key.find())
                wrong.add(name + ": names a key or a command (" + key.group() + ")");
        }

        assertTrue(wrong.isEmpty(), "Descriptions to shorten (keys and commands go to DemoHelp): " + wrong);
    }

    @Test
    void theDescriptionRuleFindsKeysAndCommands() {
        for (String wrong : List.of("E pulls a lever.", "Press F5 to save.", "Tab draws the boxes.",
                "Commands: entities list.", "Command: discord.", "Page Up doubles it."))
            assertTrue(KEY_OR_COMMAND.matcher(wrong).find(), wrong);
        for (String right : List.of("A map made with Tiled.", "Graph, Dijkstra and A*.", "A 3D scene in 2D.",
                "A window of 480 x 270 pixels.", "The color space of the scene.", "A TCP server."))
            assertFalse(KEY_OR_COMMAND.matcher(right).find(), right);
    }

    @Test
    void everySceneHasAGroupAndAKind() {
        for (DemoScenes.Entry<?> entry : DemoScenes.ALL) {
            assertNotNull(entry.group(), nameOf(entry));
            assertNotNull(entry.kind(), nameOf(entry));
            // The image references are a group and a kind at once, like the stress tests
            assertEquals(entry.group() == EDemoGroup.REFERENCES, entry.kind() == EDemoKind.REFERENCE, nameOf(entry));
            assertEquals(entry.group() == EDemoGroup.STRESS, entry.kind() == EDemoKind.STRESS, nameOf(entry));
        }

        for (EDemoGroup group : EDemoGroup.values())
            assertFalse(group.label().isEmpty(), group.name());
        for (EDemoKind kind : EDemoKind.values())
            assertFalse(kind.label().isEmpty(), kind.name());
    }

    // The name of a zone is a word of the command zone; its line is short, the summary grows by lines
    @Test
    void zonesHaveUniqueNamesAndShortLines() {
        for (DemoScenes.Entry<?> entry : DemoScenes.ALL) {
            Set<String> names = new HashSet<>();
            for (DemoScenes.Zone zone : entry.zones()) {
                String where = nameOf(entry) + ", zone " + zone.name();
                assertTrue(zone.name().matches("[a-z][a-z0-9-]*"), where);
                assertTrue(names.add(zone.name()), where + " is declared twice");
                assertFalse(zone.line().isEmpty(), where);
                assertTrue(zone.line().length() <= DemoScenes.MAX_ZONE_LINE,
                        where + ": " + zone.line().length() + " characters");
                assertFalse(zone.line().contains("\n"), where);
            }
        }
    }

    // A table that names a scene removed, merged or renamed is out of date: it follows the objectives
    @Test
    void tablesNameRegisteredScenes() {
        Set<String> registered = registeredNames();
        for (Map.Entry<String, String> separate : SEPARATE.entrySet()) {
            assertTrue(registered.contains(separate.getKey()),
                    separate.getKey() + " of SEPARATE is not a scene of DemoScenes any more");
            assertFalse(separate.getValue().isEmpty(), separate.getKey());
        }
        for (String scene : PENDING.keySet()) {
            assertTrue(registered.contains(scene), scene + " of PENDING is not a scene of DemoScenes any more: "
                    + "remove its line, its objective (" + PENDING.get(scene) + ") is done for it");
        }
    }

    // One scene per group of features: two scenes of a group and a kind are merged, unless SEPARATE says why not
    // (or PENDING which objective does it). The image references are one scene per set of pictures, never merged.
    @Test
    void oneScenePerGroupAndKind() {
        Map<String, List<String>> scenes = new TreeMap<>();
        for (DemoScenes.Entry<?> entry : DemoScenes.ALL) {
            String name = nameOf(entry);
            if (entry.kind() == EDemoKind.REFERENCE || SEPARATE.containsKey(name) || PENDING.containsKey(name))
                continue;
            scenes.computeIfAbsent(entry.group() + " / " + entry.kind(), key -> new ArrayList<>()).add(name);
        }

        Map<String, List<String>> crowded = new HashMap<>();
        for (Map.Entry<String, List<String>> group : scenes.entrySet()) {
            if (group.getValue().size() > 1)
                crowded.put(group.getKey(), group.getValue());
        }
        assertTrue(crowded.isEmpty(), "Scenes of the same group and kind, to merge or to give a reason in "
                + "SEPARATE: " + crowded);
    }

    // "demoHelp = DemoHelp.of(this)", "zones = DemoZones.of(this, camera)": the field that keeps the help or the zones
    private static final Pattern HELP_OR_ZONES = Pattern.compile("(?:(\\w+)\\s*=\\s*)?(Demo(?:Help|Zones)\\.of)\\(");

    // The DemoHelp and the DemoZones a source creates and never draws: the name of the field without
    // "field.display()", or the call whose result is not kept
    private static Set<String> neverDrawn(String source) {
        Set<String> missing = new TreeSet<>();
        Matcher created = HELP_OR_ZONES.matcher(source);
        while (created.find()) {
            String field = created.group(1);
            if (field == null)
                missing.add(created.group(2) + " not kept");
            else if (!Pattern.compile("\\b" + field + "\\.display\\(\\)").matcher(source).find())
                missing.add(field);
        }
        return missing;
    }

    // Neither is a displayable of its scene: the scene draws the titles of its zones with its world and its help
    // panel last
    @Test
    void scenesDrawTheHelpAndTheZonesTheyCreate() throws IOException {
        Set<String> wrong = new TreeSet<>();
        Path root = scenesRoot();
        for (Path source : sceneSources(root)) {
            for (String missing : neverDrawn(Files.readString(source)))
                wrong.add(root.relativize(source) + ": " + missing);
        }
        assertTrue(wrong.isEmpty(), "DemoHelp or DemoZones created and never drawn (display()): " + wrong);
    }

    @Test
    void theDrawingRuleFindsAHelpNeverDrawn() {
        assertEquals(Set.of("demoHelp"), neverDrawn("demoHelp = DemoHelp.of(this).keys(\"E\");\nhelp.display();"));
        assertEquals(Set.of("zones"), neverDrawn("zones = DemoZones.of(this, camera);\ndemoHelp.display();"));
        assertEquals(Set.of("DemoHelp.of not kept"), neverDrawn("DemoHelp.of(this).keys(\"E\");"));
        assertEquals(Set.of(), neverDrawn("help = DemoHelp.of(this);\nif (shown)\n    help.display();"));
    }

    // <Group>2D or <Group>3D: no prefix Test, no suffix Scene before the dimension (Scene3D is the scene of the 3D)
    @Test
    void sceneNamesEndWithTheirDimension() {
        Set<String> wrong = new TreeSet<>();
        for (String name : registeredNames()) {
            if (PENDING.containsKey(name))
                continue;
            boolean sceneSuffix = name.matches(".+Scene[23]D");
            if (!name.matches("[A-Z]\\w*[23]D") || name.startsWith("Test") || sceneSuffix)
                wrong.add(name);
        }
        assertTrue(wrong.isEmpty(), "Scenes to rename <Group>2D or <Group>3D: " + wrong);
    }
}
