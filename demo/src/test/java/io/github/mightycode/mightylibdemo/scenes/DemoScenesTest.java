package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.TemplateSceneLoading;
import io.github.mightycode.mightylibdemo.main.DemoLoadingScene;
import io.github.mightycode.mightylibdemo.scenes.devtools.CommandsZone;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

// Every scene of the demo is registered (DemoScenes), under the identifier the scripts and the docs use, with a
// group and a kind; one scene per group and kind unless a reason is written here
class DemoScenesTest {
    private static final String MODULE = "demo/";

    // The scenes that stay next to the scene of their group and kind: relative class name -> why it is not a zone
    // of that scene (too big, too different). A scene renamed is renamed here too; a scene alone in its group and
    // kind has no line (separateLinesAreNeeded).
    private static final Map<String, String> SEPARATE = separateScenes();

    private static Map<String, String> separateScenes() {
        Map<String, String> separate = new TreeMap<>();
        separate.put("JavaPlatformer2D", "The sample game written in Java, next to LuaPlatformer2D written in Lua: "
                + "the same entities from each language.");
        separate.put("Duel2D", "Two players on one screen and no map, where the other sample games have one player "
                + "in rooms of Tiled.");
        separate.put("Throw2D", "Played in turns over a ground that goes by, from a menu to a result, where the "
                + "other sample games are played at the same time in rooms or in halves of the screen.");
        separate.put("Submarine2D", "The only shooter and the only view that moves on by itself: the scrolling by pixels "
                + "of the screen with everything a game draws, in the main window at a small virtual size.");
        separate.put("Greenhouse2D", "Played in its menus, the only sample game without a character: a grid of six "
                + "hundred elements, and panels over a game that goes on.");
        separate.put("GreenhouseMenu2D", "The menu of the saves of Greenhouse2D, a scene of its own as in a real game: the "
                + "save played goes from a scene to the other, and a list filled by the workers is not in its replays.");
        separate.put("Materials2D", "Materials, meshes, blend modes, custom renderers and defines of shaders: what is "
                + "under the renderers, too much for the scene of the sprites, the texts and the tile maps.");
        separate.put("Particles2D", "Five zones of particles that move all the time and a lighting: with the zones of "
                + "the sprites or of the materials, the world would hold ten of them.");
        separate.put("Effects2D", "The effects of the sprites, of the particles and of the screen together, measured at the "
                + "scale of a game: what the scene of each one leaves apart.");
        separate.put("RopeSimulation2D", "A simulation played with the mouse, 540 lines: a toy of its own, not a "
                + "bench of the shapes.");
        separate.put("Tweaks2D", "The tweaks: values saved in data/tweaks.txt and an inspector window of their own; "
                + "with the five zones of DevTools2D the world would hold seven benches.");
        separate.put("Gamepads2D", "Needs a gamepad, a fixed interface per gamepad: apart from the actions and "
                + "the keyboard.");
        separate.put("Sound2D", "A scene to listen to, apart from the widgets to look at.");
        separate.put("SoundMap2D", "A map of several screens with a free camera, next to the fixed interface of "
                + "Sound2D.");
        separate.put("SaveSlots2D", "Writes the save slots in the folder of the player, with a fixed "
                + "interface: not a zone of the resources read.");
        separate.put("Network2D", "Opens a TCP server and its client: sockets Services2D and Windows2D must "
                + "not open.");
        separate.put("LuaScripts2D", "The script service (require, functions of Java, errors, budget, memory): a "
                + "system of its own, with its test.");
        separate.put("CollisionGrid2D", "A grid of obstacles tested near the mouse: nothing shared with the "
                + "graphs of the pathfinding.");
        separate.put("WaveFunctionCollapse2D", "A map generated from the rules of a tile set: nothing shared with "
                + "the graphs of the pathfinding.");
        separate.put("Game3D2D", "A 2D animation in a 3D scene, where both pipelines meet: apart from the scene "
                + "of the 3D lighting.");
        separate.put("TerrainGeneration3D", "A generated terrain with its own mesh, an algorithm shown in 3D: "
                + "apart from the scene of the 3D lighting.");
        return separate;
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

    // The relative class name in lower case: "scene Sprites2D" and "scene sub.MyScene" work (a class of a sub-package)
    @Test
    void identifierIsTheRelativeClassName() {
        assertEquals("demo:sprites2d", DemoScenes.IdOf(Sprites2D.class).toString());
        assertEquals("demo:devtools.commandszone", DemoScenes.IdOf(CommandsZone.class).toString());
        assertEquals("devtools.CommandsZone", DemoScenes.RelativeName(CommandsZone.class));
        assertEquals(DemoLoadingScene.class.getName(), DemoScenes.RelativeName(DemoLoadingScene.class));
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

    // A table that names a scene removed, merged or renamed is out of date
    @Test
    void tablesNameRegisteredScenes() {
        Set<String> registered = registeredNames();
        for (Map.Entry<String, String> separate : SEPARATE.entrySet()) {
            assertTrue(registered.contains(separate.getKey()),
                    separate.getKey() + " of SEPARATE is not a scene of DemoScenes any more");
            assertFalse(separate.getValue().isEmpty(), separate.getKey());
        }
    }

    // A line of SEPARATE is the reason a scene stays next to another of its group and kind: a scene alone there
    // (image references left out) needs none
    @Test
    void separateLinesAreNeeded() {
        Set<String> alone = new TreeSet<>();
        for (DemoScenes.Entry<?> entry : DemoScenes.ALL) {
            String name = nameOf(entry);
            if (!SEPARATE.containsKey(name))
                continue;
            boolean shared = DemoScenes.ALL.stream().anyMatch(other -> other != entry
                    && other.kind() != EDemoKind.REFERENCE && other.group() == entry.group()
                    && other.kind() == entry.kind());
            if (!shared)
                alone.add(name + " (" + entry.group() + " / " + entry.kind() + ")");
        }
        assertTrue(alone.isEmpty(), "Lines of SEPARATE to remove, their scene is alone in its group and kind: "
                + alone);
    }

    // One scene per group of features: two scenes of a group and a kind are merged, unless SEPARATE says why not.
    // The image references are one scene per set of pictures, never merged.
    @Test
    void oneScenePerGroupAndKind() {
        Map<String, List<String>> scenes = new TreeMap<>();
        for (DemoScenes.Entry<?> entry : DemoScenes.ALL) {
            String name = nameOf(entry);
            if (entry.kind() == EDemoKind.REFERENCE || SEPARATE.containsKey(name))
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

    // "demoHelp = DemoHelp.of(this)", "zones = DemoZones.of(this, camera)", "zones = DemoZones.of3D(this, camera)",
    // "zones = DemoZones.screen(this)": the field that keeps the help or the zones
    private static final Pattern HELP_OR_ZONES =
            Pattern.compile("(?:(\\w+)\\s*=\\s*)?(DemoHelp\\.of|DemoZones\\.(?:of3D|of|screen))\\(");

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
        assertEquals(Set.of("zones"), neverDrawn("zones = DemoZones.of3D(this, camera);\ndemoHelp.display();"));
        assertEquals(Set.of("zones"), neverDrawn("zones = DemoZones.screen(this);\ndemoHelp.display();"));
        assertEquals(Set.of("DemoZones.screen not kept"),
                neverDrawn("DemoZones.screen(this).place(\"a\", 0, 0, 1, 1);"));
        assertEquals(Set.of("DemoHelp.of not kept"), neverDrawn("DemoHelp.of(this).keys(\"E\");"));
        assertEquals(Set.of(), neverDrawn("help = DemoHelp.of(this);\nif (shown)\n    help.display();"));
    }

    // The help names a key by its label in the layout of the keyboard (DemoHelp.key) and shows the keys of the camera
    // and ESCAPE itself: a line of keys(...) that starts with a letter alone ("F calls...") names a position of
    // QWERTY, a text that writes "Z Q S D", "W A S D" or "ESC: menu" repeats the help or a layout
    private static final Pattern KEY_LETTER = Pattern.compile("^[A-Za-z]:? ");
    private static final Pattern WRITTEN_KEYS =
            Pattern.compile("\\b(?:Z ?Q ?S ?D|W ?A ?S ?D)\\b|\\bESC(?:APE)? ?: ?menu\\b");

    // The lines of keys(...) that start with a letter alone on purpose: beginning of the line -> why
    private static final Map<String, String> LETTER_ALLOWED = Map.of(
            "A box on the plate", "The article A, not a key (JavaPlatformer2D).",
            "A click on the field", "The article A, not a key (GUIWidgets2D).");

    // A string literal of a source and whether it is an argument of a call .keys(...)
    private static final class Literal {
        final String text;
        final boolean inKeys;

        Literal(String text, boolean inKeys) {
            this.text = text;
            this.inKeys = inKeys;
        }
    }

    // The string literals of a source, comments and characters skipped (no text blocks in Java 11)
    private static List<Literal> literals(String source) {
        List<Literal> found = new ArrayList<>();
        // The depths of the parentheses of the calls .keys( still open
        Deque<Integer> keysCalls = new ArrayDeque<>();
        int depth = 0;
        int i = 0;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (source.startsWith("//", i)) {
                int end = source.indexOf('\n', i);
                i = end < 0 ? source.length() : end;
            } else if (source.startsWith("/*", i)) {
                int end = source.indexOf("*/", i + 2);
                i = end < 0 ? source.length() : end + 2;
            } else if (c == '\'') {
                i += source.charAt(i + 1) == '\\' ? 4 : 3;
            } else if (c == '"') {
                StringBuilder text = new StringBuilder();
                ++i;
                while (i < source.length() && source.charAt(i) != '"') {
                    if (source.charAt(i) == '\\')
                        ++i;
                    text.append(source.charAt(i));
                    ++i;
                }
                ++i;
                found.add(new Literal(text.toString(), !keysCalls.isEmpty()));
            } else {
                if (c == '(') {
                    ++depth;
                    if (i >= 5 && source.startsWith(".keys", i - 5))
                        keysCalls.push(depth);
                } else if (c == ')') {
                    if (!keysCalls.isEmpty() && keysCalls.peek() == depth)
                        keysCalls.pop();
                    --depth;
                }
                ++i;
            }
        }
        return found;
    }

    // The literals of a source that break the rule of the keys
    private static Set<String> hardCodedKeys(String source) {
        Set<String> wrong = new TreeSet<>();
        for (Literal literal : literals(source)) {
            boolean allowed = LETTER_ALLOWED.keySet().stream().anyMatch(literal.text::startsWith);
            if ((literal.inKeys && !allowed && KEY_LETTER.matcher(literal.text).find())
                    || WRITTEN_KEYS.matcher(literal.text).find())
                wrong.add(literal.text);
        }
        return wrong;
    }

    @Test
    void helpNamesKeysByTheirLabelAndIsNotRepeated() throws IOException {
        Set<String> wrong = new TreeSet<>();
        Path root = scenesRoot();
        for (Path source : sceneSources(root)) {
            for (String literal : hardCodedKeys(Files.readString(source)))
                wrong.add(root.relativize(source) + ": \"" + literal + "\"");
        }
        assertTrue(wrong.isEmpty(), "Keys written in the text (name them by demoHelp.key(GLFW_KEY_...), leave the "
                + "camera and ESCAPE to DemoHelp, or give the reason in LETTER_ALLOWED): " + wrong);
    }

    @Test
    void theKeyRuleFindsHardCodedKeys() {
        assertEquals(Set.of("F calls a script"), hardCodedKeys("help.keys(\"F calls a script\");"));
        assertEquals(Set.of("C: sends"), hardCodedKeys("help.keys(a, f(\"x\"), \"C: sends\")"));
        assertEquals(Set.of(), hardCodedKeys("help.keys(help.key(GLFW_KEY_F) + \" calls a script\");"));
        assertEquals(Set.of(), hardCodedKeys("help.keys(\"A box on the plate opens the gate\");"));
        assertEquals(Set.of(), hardCodedKeys("text.setText(\"F calls\"); help.keys(\"Space jumps\");"));
        assertEquals(Set.of("Z Q S D: camera", "ZQSD/arrows", "ESC: menu"),
                hardCodedKeys("a(\"Z Q S D: camera\", \"ZQSD/arrows\", \"ESC: menu\");"));
        assertEquals(Set.of(), hardCodedKeys("// help.keys(\"F calls\") ZQSD\n/* \"ESC: menu\" */ char c = '\"';"));
        assertEquals(Set.of(), hardCodedKeys("a(\"WASDX\", \"an escape: menus\");"));
    }

    // <Group>2D or <Group>3D: no prefix Test, no suffix Scene before the dimension (Scene3D is the scene of the 3D)
    @Test
    void sceneNamesEndWithTheirDimension() {
        Set<String> wrong = new TreeSet<>();
        for (String name : registeredNames()) {
            boolean sceneSuffix = name.matches(".+Scene[23]D");
            if (!name.matches("[A-Z]\\w*[23]D") || name.startsWith("Test") || sceneSuffix)
                wrong.add(name);
        }
        assertTrue(wrong.isEmpty(), "Scenes to rename <Group>2D or <Group>3D: " + wrong);
    }
}
