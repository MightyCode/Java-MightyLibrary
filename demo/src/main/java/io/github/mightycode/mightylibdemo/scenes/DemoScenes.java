package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.SceneArguments;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * The scenes of the demo, registered by DemoPlugin like the scenes of a real game: what the command scene and the
 * menu offer. A new scene of the demo is added here (a test checks that none is missing).
 * Identifier: the class name relative to this package, in lower case (demo:scene2d, demo:sub.myscene for a scene
 * sub.MyScene of a sub-package), so "scene Scene2D" and "scene sub.MyScene" work.
 */
public final class DemoScenes {
    // The longest description of a scene: what it shows, in two sentences at most; its keys and its commands are
    // in its help
    public static final int MAX_DESCRIPTION = 250;
    // The longest line of a zone
    public static final int MAX_ZONE_LINE = 100;

    /**
     * A zone of a scene made of several: its name (the word of the command zone) and its line in the summary of
     * the scene, also the title of the zone in the world.
     */
    public static final class Zone {
        private final String name;
        private final String line;

        private Zone(String name, String line) {
            this.name = name;
            this.line = line;
        }

        public String name() { return name; }

        public String line() { return line; }
    }

    static final class Entry<T extends Scene> {
        private final Class<T> type;
        private final Supplier<T> factory;
        private final EDemoGroup group;
        private final EDemoKind kind;
        private final String description;
        // Null: any words
        private final SceneArguments arguments;
        private final List<Zone> zones = new ArrayList<>();

        private Entry(Class<T> type, Supplier<T> factory, EDemoGroup group, EDemoKind kind, String description,
                      SceneArguments arguments) {
            this.type = type;
            this.factory = factory;
            this.group = group;
            this.kind = kind;
            this.description = description;
            this.arguments = arguments;
        }

        Class<T> type() { return type; }

        EDemoGroup group() { return group; }

        EDemoKind kind() { return kind; }

        String description() { return description; }

        // One more zone of the scene, in the order of the world (the order of the keys next and previous zone)
        Entry<T> zone(String name, String line) {
            zones.add(new Zone(name, line));
            return this;
        }

        // Empty for a scene without zones
        List<Zone> zones() { return Collections.unmodifiableList(zones); }

        private void register(EngineRegistry registry) {
            registry.scenes().register(IdOf(type), type, factory, description, arguments);
        }
    }

    private static <T extends Scene> Entry<T> scene(Class<T> type, Supplier<T> factory, EDemoGroup group,
                                                    EDemoKind kind, String description) {
        return new Entry<>(type, factory, group, kind, description, null);
    }

    // A scene whose arguments the command scene checks and completes
    private static <T extends Scene> Entry<T> scene(Class<T> type, Supplier<T> factory, EDemoGroup group,
                                                    EDemoKind kind, String description, SceneArguments arguments) {
        return new Entry<>(type, factory, group, kind, description, arguments);
    }

    static final List<Entry<?>> ALL = List.of(
            scene(MenuScene.class, MenuScene::new, EDemoGroup.MENU, EDemoKind.TESTBED,
                    "The menu of the demo: the registered scenes, filtered, sorted and described."),
            scene(EntitiesScene2D.class, EntitiesScene2D::new, EDemoGroup.GAMES, EDemoKind.SAMPLE_GAME,
                    "The sample game of the entities in Java: rooms made with Tiled where a lever opens a door, a "
                            + "box on a plate opens a gate, a box is carried and a gem stays taken. What each "
                            + "room remembers is written in the data of the player."),
            scene(Combat2D.class, Combat2D::new, EDemoGroup.GAMES, EDemoKind.TESTBED,
                    "The combat of the entities: strikes in four directions, hitboxes and hurtboxes filtered by "
                            + "category, knockback, an invincibility that blinks. A player of Java against an "
                            + "enemy, a lever and a dummy of Lua that strikes with the boxes of its frames."),
            scene(LuaPlatformer2D.class, LuaPlatformer2D::new, EDemoGroup.GAMES, EDemoKind.SAMPLE_GAME,
                    "The sample game of the entities in Lua: a room of Tiled whose every object, the player "
                            + "included, is the entity of a script (levers, doors, an enemy, a turret, a crate). "
                            + "Some keep their state, and an edited script is read again while the game runs."),
            scene(GameTime2D.class, GameTime2D::new, EDemoGroup.GAMES, EDemoKind.TESTBED,
                    "The time of the game: a pause menu that stops the worlds, the scripts, a sound and the rumble "
                            + "while the menu and the music go on. A hit stop on a click, the scale of the time, "
                            + "and a row paused alone by a child clock."),
            scene(LuaScripts2D.class, LuaScripts2D::new, EDemoGroup.ENGINE, EDemoKind.TESTBED,
                    "Scripts in Lua 5.4: squares placed at each tick by a script that requires another one and "
                            + "calls a function of Java. A script that fails and one that never ends are stopped, "
                            + "shown and logged; the calls, the time and the memory of the state are shown."),
            scene(AnimationEvents2D.class, AnimationEvents2D::new, EDemoGroup.GAMES, EDemoKind.TESTBED,
                    "The animations read from an export of Aseprite: clips from the tags, origin, points and boxes "
                            + "from the slices, events of the frames. A knight plays them through a state machine "
                            + "(idle, walk, attack), its events listed with their frame."),
            scene(PhysicsCratesScene.class, PhysicsCratesScene::new, EDemoGroup.GAMES, EDemoKind.TESTBED,
                    "The arcade 2D physics, the display at the pixel and the follow camera together, in a window of "
                            + "480 x 270 pixels. The scenario of the acceptance test replays (crates, platforms, "
                            + "a press, a fast player), then the scene is a sandbox of edited tiles."),
            scene(BatchRenderers2D.class, BatchRenderers2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED,
                    "The renderers that go through the 2D batch: wrapped texts, animations, the debug renderers "
                            + "(nodes, graph, matrix) and a tile map larger than the screen under a camera that "
                            + "follows a path. The mode of the batch changes to compare the pictures."),
            scene(BatchStress2D.class, BatchStress2D::new, EDemoGroup.STRESS, EDemoKind.STRESS,
                    "Measure of the 2D drawing: thousands of turning rectangles, the seven vector shapes mixed, or "
                            + "a mix like in a game (slimes, tiles, shapes, texts). The mode of the batch and the "
                            + "sort by state change; the render time and the draw calls are shown."),
            scene(ViewCulling2D.class, ViewCulling2D::new, EDemoGroup.STRESS, EDemoKind.STRESS,
                    "The view culling of the 2D draws: a world twenty screens large filled with every batched "
                            + "renderer, under a camera that moves, zooms and turns. The counters show the draws "
                            + "tested, culled and without box; the box of each draw can be drawn."),
            scene(Tweaks2D.class, Tweaks2D::new, EDemoGroup.DEV_TOOLS, EDemoKind.TESTBED,
                    "Tweakable values in game: a square whose speed, size, color and motion are global tweaks and "
                            + "whose label is a tweak of its group. The values changed are written to "
                            + "data/tweaks.txt and are back at the next start."),
            scene(TweakInspector2D.class, TweakInspector2D::new, EDemoGroup.DEV_TOOLS, EDemoKind.TESTBED,
                    "The inspector window of the tweaks: global settings on several levels and bouncing squares, "
                            + "each with its group of values, monitors (position, velocity, bounces) and buttons "
                            + "(respawn, freeze)."),
            scene(CollisionGridScene2D.class, CollisionGridScene2D::new, EDemoGroup.ALGORITHMS, EDemoKind.TESTBED,
                    "Collision2DGrid: obstacles sorted into the cells of a grid, only the ones near the rectangle "
                            + "that follows the mouse are tested. Grey: ignored, blue: tested, red: colliding."),
            scene(CommandsScene2D.class, CommandsScene2D::new, EDemoGroup.DEV_TOOLS, EDemoKind.TESTBED,
                    "A scene with its own command, spawn, that creates shapes."),
            scene(ConsoleFeedScene.class, ConsoleFeedScene::new, EDemoGroup.DEV_TOOLS, EDemoKind.TESTBED,
                    "Writes a line of every type in the console at a regular pace, to try scrolling, filters and "
                            + "selection while the log moves."),
            scene(SharedMaterial2D.class, SharedMaterial2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED,
                    "Materials shared by renderers: a grid of sprites on one material whose texture and blend mode "
                            + "change, rectangles with a color of their own on one material, two renderers on one "
                            + "mesh, the five blend modes, and the stats counters.")
                    .zone("grid", "Shared material: a grid of sprites on one material, its texture and blend "
                            + "mode changed once")
                    .zone("colors", "Renderer values: rectangles on one material, each with its own color")
                    .zone("mesh", "Shared mesh: two renderers draw the same vertices")
                    .zone("blend", "Blend modes: the five modes over the same background"),
            scene(CustomRenderer2D.class, CustomRenderer2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED,
                    "Custom geometry with a custom shader: stars drawn by a MeshRenderer subclass and by a Mesh of "
                            + "the scene, with or without the depth test."),
            scene(ColorSpaceSplit2D.class, ColorSpaceSplit2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED,
                    "The same 2D picture in linear (left half) and gamma (right half): a control ramp, alpha "
                            + "blends, a filtered texture and anti-aliased text."),
            scene(ColorSpaceSplit3D.class, ColorSpaceSplit3D::new, EDemoGroup.RENDERING_3D, EDemoKind.TESTBED,
                    "The same lit 3D scene in linear (left half) and gamma (right half) with the same camera: the "
                            + "lighting is softer on the left."),
            scene(DebugDrawing2D.class, DebugDrawing2D::new, EDemoGroup.DEV_TOOLS, EDemoKind.TESTBED,
                    "The debug drawings of a view, each lifetime: a cross and an arrow redrawn at each frame, a "
                            + "trail kept 3 seconds, a line while a key is held, a circle for 120 frames, a "
                            + "rectangle until removed, texts on the screen."),
            scene(DisplayModesScene.class, DisplayModesScene::new, EDemoGroup.ENGINE, EDemoKind.TESTBED,
                    "Windowed, exclusive fullscreen and borderless modes, a second window, the border and the "
                            + "resizing."),
            scene(DocumentationScene.class, DocumentationScene::new, EDemoGroup.RESOURCES, EDemoKind.TESTBED,
                    "The reference scene: read its source code, each step of the life of a scene and of its "
                            + "resources is explained."),
            scene(EngineServices2D.class, EngineServices2D::new, EDemoGroup.ENGINE, EDemoKind.TESTBED,
                    "The services of the engine and their plugins, the sound in use (OpenAL or silent) and the "
                            + "overlay of the tick_counter service of the demo, under the console."),
            scene(DiscordPresence2D.class, DiscordPresence2D::new, EDemoGroup.ENGINE, EDemoKind.TESTBED,
                    "The presence of the player on Discord (DiscordPlugin, application of the demo): the state of "
                            + "the service, a menu, a level with its elapsed time and a party, a boss with a "
                            + "small image. Discord must run on this computer; off under the test kit."),
            scene(FallbackScene.class, FallbackScene::new, EDemoGroup.RESOURCES, EDemoKind.TESTBED,
                    "Resources that can't be used (unknown texture, missing file, unknown font or sound) are "
                            + "replaced by fallbacks instead of crashing the game."),
            scene(Game3D2D.class, Game3D2D::new, EDemoGroup.RENDERING_3D, EDemoKind.TESTBED,
                    "A 2D animated slime drawn in a 3D scene, next to a textured cube, with a free camera."),
            scene(GamepadFeatures2D.class, GamepadFeatures2D::new, EDemoGroup.INPUT, EDemoKind.TESTBED,
                    "What SDL gives of each gamepad: model, capabilities, the buttons held by their label, rumble "
                            + "presets that combine, the sensors and a crosshair moved by the gyroscope, the "
                            + "color of the light, the fingers of a touchpad. Fixed interface, no camera."),
            scene(GamepadScene.class, GamepadScene::new, EDemoGroup.INPUT, EDemoKind.TESTBED,
                    "One square per player, moved by the sticks of up to four gamepads, with the list of the "
                            + "buttons and axes."),
            scene(GLLoading.class, GLLoading::new, EDemoGroup.RESOURCES, EDemoKind.TESTBED,
                    "Loads several big generated textures, sent to the GPU by strips with the time left in each "
                            + "frame, so the game keeps running."),
            scene(GUIWidgetsScene.class, GUIWidgetsScene::new, EDemoGroup.GUI_SOUND, EDemoKind.TESTBED,
                    "Sliders, a selector, a shaking effect and a positional sound that follows a moving square."),
            scene(InputSimulationScene.class, InputSimulationScene::new, EDemoGroup.INPUT, EDemoKind.TESTBED,
                    "The state of each action of the game tick by tick (held, presses, releases, value, simulated) "
                            + "and of each axis, from the keys, the gamepads or the simulated inputs, listed on "
                            + "the screen."),
            scene(KeyboardLayoutScene.class, KeyboardLayoutScene::new, EDemoGroup.INPUT, EDemoKind.TESTBED,
                    "The keys held, each with its position and its label in the layout of the system (they differ "
                            + "on an AZERTY keyboard), and the text typed."),
            scene(LayeredTexture2D.class, LayeredTexture2D::new, EDemoGroup.RESOURCES, EDemoKind.TESTBED,
                    "A data read from several files with its own fallback: a character made of stacked layers, an "
                            + "unknown layered picture (blue stripes, not the checkerboard) and an unknown texture."),
            scene(MultiWindowScene.class, MultiWindowScene::new, EDemoGroup.ENGINE, EDemoKind.TESTBED,
                    "Several windows: a dialog that blocks the main one, a tool window and a second context with "
                            + "its own scene."),
            scene(NetworkScene2D.class, NetworkScene2D::new, EDemoGroup.ENGINE, EDemoKind.TESTBED,
                    "A TCP server and its client in the same game, on localhost and a free port: each side sends a "
                            + "message, and the log shows what the other one received."),
            scene(PathfindingScene2D.class, PathfindingScene2D::new, EDemoGroup.ALGORITHMS, EDemoKind.TESTBED,
                    "Graph, Dijkstra and A*: paint walls with the mouse, move the start and the end, and see the "
                            + "shortest path."),
            scene(PixelPerfect2D.class, PixelPerfect2D::new, EDemoGroup.GAMES, EDemoKind.TESTBED,
                    "Pixel-perfect display: a window of 480 x 270 virtual pixels scaled by a whole factor with "
                            + "borders, a world in tiles of 16 pixels, a slime and a camera that move below the "
                            + "pixel, the camera rounded to the pixel, the cursor in units."),
            scene(PreloadScene.class, PreloadScene::new, EDemoGroup.RESOURCES, EDemoKind.TESTBED,
                    "Loads the next scene in advance while this one runs, so the switch only shows a short loading "
                            + "screen."),
            scene(ReducedGraphScene2D.class, ReducedGraphScene2D::new, EDemoGroup.ALGORITHMS, EDemoKind.TESTBED,
                    "ReducedGraph: the graph of the free cells of a grid reduced to its intersections (white), the "
                            + "cells between two of them drawn as one colored link. Walls are painted or erased "
                            + "with the mouse, and the reduced graph is built again."),
            scene(Reference3D.class, Reference3D::new, EDemoGroup.REFERENCES, EDemoKind.REFERENCE,
                    "Reference scene of the image tests, do not change it without generating its references again: "
                            + "lit cubes, a Phong material and a texture, still."),
            scene(ReferenceColorSpace2D.class, ReferenceColorSpace2D::new, EDemoGroup.REFERENCES, EDemoKind.REFERENCE,
                    "Reference scene of the image tests, do not change it without generating its references again: "
                            + "the same picture in linear (left) and gamma (right), a ramp of greys, alpha "
                            + "blends, a filtered texture and a text, still."),
            scene(ReferencePaths2D.class, ReferencePaths2D::new, EDemoGroup.REFERENCES, EDemoKind.REFERENCE,
                    "Reference scene of the image tests, do not change it without generating its references again: "
                            + "vector paths with holes, both fill rules, edges that cross, curves, thick strokes "
                            + "with each join and cap, dashes with an offset, still."),
            scene(ReferenceSVG2D.class, ReferenceSVG2D::new, EDemoGroup.REFERENCES, EDemoKind.REFERENCE,
                    "Reference scene of the image tests, do not change it without generating its references again: "
                            + "the SVG files of the demo drawn as vectors, at several sizes, tinted, faded, "
                            + "turned, mirrored, stretched, with a dashed outline, still."),
            scene(ReferenceShapesText2D.class, ReferenceShapesText2D::new, EDemoGroup.REFERENCES, EDemoKind.REFERENCE,
                    "Reference scene of the image tests, do not change it without generating its references again: "
                            + "texts of the fonts of the engine, the seven vector shapes, strokes, joins, caps "
                            + "and points, still."),
            scene(ReferenceSprites2D.class, ReferenceSprites2D::new, EDemoGroup.REFERENCES, EDemoKind.REFERENCE,
                    "Reference scene of the image tests, do not change it without generating its references again: "
                            + "textures, animations on a fixed frame and a tile map, still."),
            scene(ResourceSourcesScene2D.class, ResourceSourcesScene2D::new, EDemoGroup.RESOURCES, EDemoKind.TESTBED,
                    "The sources of the resources: a texture of the game folder replaced by the jar of the demo "
                            + "(same path), a texture added by the demo through its own textures.json, and the "
                            + "sources that have each file."),
            scene(RopeSimulation2D.class, RopeSimulation2D::new, EDemoGroup.VECTOR, EDemoKind.TESTBED,
                    "A rope simulation driven by the mouse."),
            scene(Scene2D.class, Scene2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED,
                    "The main 2D test scene: tile map, animations and texts."),
            scene(SceneArguments2D.class, SceneArguments2D::new, EDemoGroup.DEV_TOOLS, EDemoKind.TESTBED,
                    "The arguments a scene declares for the command scene (SceneArguments): its words are "
                            + "completed, a wrong one is refused before the scene changes, and the words received "
                            + "are shown as typed.", SceneArguments2D.ARGUMENTS),
            scene(Scene3D.class, Scene3D::new, EDemoGroup.RENDERING_3D, EDemoKind.TESTBED,
                    "The main 3D test scene: cubes and models lit by several lights, with a free camera."),
            scene(Scene3DBis.class, Scene3DBis::new, EDemoGroup.RENDERING_3D, EDemoKind.TESTBED,
                    "A second 3D test scene with cubes and lights."),
            scene(ScreenshotScene2D.class, ScreenshotScene2D::new, EDemoGroup.DEV_TOOLS, EDemoKind.TESTBED,
                    "Screenshot.request: the whole window, or the region of the yellow frame at half its size, "
                            + "saved in screenshots/ of the folder of the player. The state of each request "
                            + "(waiting, written, failed) and its file are shown."),
            scene(SVGScene.class, SVGScene::new, EDemoGroup.VECTOR, EDemoKind.TESTBED,
                    "The SVG files of the demo drawn as vectors in the 2D batch: sizes, currentColor, a dashed "
                            + "outline that keeps its width in pixels, gradients computed per pixel. The geometry "
                            + "of a file is built at the level of detail of its size on screen."),
            scene(ShaderDefines2D.class, ShaderDefines2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED,
                    "The defines of the shaders: two entries of shaders.json on the same files, one tinted by a "
                            + "define of its entry, and a global define that inverts the colors (every shader is "
                            + "read again)."),
            scene(SoundFormatsScene.class, SoundFormatsScene::new, EDemoGroup.GUI_SOUND, EDemoKind.TESTBED,
                    "The same sound in each supported format (ogg, wav, mp3, flac), played when the mouse enters "
                            + "its line."),
            scene(TerrainGeneration3D.class, TerrainGeneration3D::new, EDemoGroup.RENDERING_3D, EDemoKind.TESTBED,
                    "A generated terrain seen with a free camera."),
            scene(SaveSlotsScene2D.class, SaveSlotsScene2D::new, EDemoGroup.RESOURCES, EDemoKind.TESTBED,
                    "The data of the player: three save slots in saves/ of its folder, written on a worker "
                            + "atomically, read again, deleted."),
            scene(TextFieldScene2D.class, TextFieldScene2D::new, EDemoGroup.INPUT, EDemoKind.TESTBED,
                    "The TextField and the focus of the window: while the field has the focus, the scene sees no "
                            + "key."),
            scene(TextPaddingScene.class, TextPaddingScene::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED,
                    "The padding of a Text, and a long text wrapped at the spaces with setMaxWidth."),
            scene(TiledMapScene2D.class, TiledMapScene2D::new, EDemoGroup.GAMES, EDemoKind.TESTBED,
                    "A map made with Tiled, read by the Tiled reader: its tile layers drawn in slices, the crates "
                            + "of its object layer between them, falling on half tiles, quarters and thin one-way "
                            + "planks. The zones of the tiles are the boxes of the arcade grid."),
            scene(TileMapReferences2D.class, TileMapReferences2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED,
                    "The references of a tile map: the same map drawn nine times, one reference each (LeftUp, Up, "
                            + "None, RightDown...); the cross marks the position of each map, at its corner, the "
                            + "middle of its side or its center."),
            scene(TwoEnginesScene.class, TwoEnginesScene::new, EDemoGroup.ENGINE, EDemoKind.TESTBED,
                    "Two engines with windows on one thread: a second engine of the demo runs in its own window "
                            + "(menu with sounds); each window gets its own inputs, closing the second one stops "
                            + "it only."),
            scene(VectorPaths2D.class, VectorPaths2D::new, EDemoGroup.VECTOR, EDemoKind.TESTBED,
                    "The vector paths: letters with holes, a ring, a star under both fill rules, overlapping "
                            + "circles, a spiral of curves flattened finer at each zoom, thick strokes with each "
                            + "join, dashes moving along their lines, a polygon whose edges cross."),
            scene(VectorShapes2D.class, VectorShapes2D::new, EDemoGroup.VECTOR, EDemoKind.TESTBED,
                    "The vector shapes: smooth edges at every zoom and rotation, strokes inside, centered or "
                            + "outside, in world units or screen pixels, filled with a color or a texture. The "
                            + "mouse over a shape names its renderer."),
            scene(WaveFunctionCollapse2D.class, WaveFunctionCollapse2D::new, EDemoGroup.ALGORITHMS, EDemoKind.TESTBED,
                    "A map generated by the Wave Function Collapse algorithm from the rules of a tile set."),
            scene(WorldUnits2D.class, WorldUnits2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED,
                    "Units of the world under a camera of 16 pixels per unit, side by side: an emblem of 32 pixels, "
                            + "the same finer at 32 pixels per unit, a text, an SVG file of 64 pixels and a map "
                            + "of tiles of 16 pixels, each with a label of 8 pixels."));

    private DemoScenes() {}

    // Called by DemoPlugin.register
    public static void Register(EngineRegistry registry) {
        for (Entry<?> entry : ALL)
            entry.register(registry);
    }

    /**
     * The class name relative to the package of the scenes (sub.MyScene), the full name for a class
     * outside of it: the name shown by the menu and the key of the dates of SceneHistory.
     */
    public static String RelativeName(Class<?> type) {
        String prefix = DemoScenes.class.getPackageName() + ".";
        return type.getName().startsWith(prefix) ? type.getName().substring(prefix.length()) : type.getName();
    }

    // The paths of the scenes (scene2d, sub.myscene), sorted: what the command scene accepts for them
    static List<String> Names() {
        List<String> names = new ArrayList<>();
        for (Entry<?> entry : ALL)
            names.add(IdOf(entry.type).path());
        Collections.sort(names);
        return names;
    }

    // The entry of a scene of the demo, null for another class (a scene of another plugin)
    static Entry<?> Find(Class<?> type) {
        for (Entry<?> entry : ALL) {
            if (entry.type == type)
                return entry;
        }
        return null;
    }

    /** The group a scene of the demo declares, null for another class. */
    public static EDemoGroup GroupOf(Class<?> type) {
        Entry<?> entry = Find(type);
        return entry == null ? null : entry.group();
    }

    /** The zones a scene of the demo declares, in their order; empty for a scene without zones or another class. */
    public static List<Zone> ZonesOf(Class<?> type) {
        Entry<?> entry = Find(type);
        return entry == null ? Collections.emptyList() : entry.zones();
    }

    // The description of the scene of this path (case ignored), null if none
    static String Description(String path) {
        for (Entry<?> entry : ALL) {
            if (IdOf(entry.type).path().equalsIgnoreCase(path))
                return entry.description;
        }
        return null;
    }

    // demo:<relative name in lower case>
    static Identifier IdOf(Class<?> type) {
        return Identifier.of(DemoPlugin.NAMESPACE, RelativeName(type).toLowerCase(Locale.ROOT));
    }
}
