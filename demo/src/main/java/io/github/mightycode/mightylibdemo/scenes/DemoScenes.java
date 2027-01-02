package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.SceneArguments;
import io.github.mightycode.mightylib.scenes.SceneManagerInterface;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * The scenes of the demo, registered by DemoPlugin like the scenes of a real game: what the command scene and the
 * menu offer. A new scene of the demo is added here (a test checks that none is missing).
 * Identifier: the class name relative to this package, in lower case (demo:sprites2d, demo:sub.myscene for a scene
 * sub.MyScene of a sub-package), so "scene Sprites2D" and "scene sub.MyScene" work.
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
            scene(Menu2D.class, Menu2D::new, EDemoGroup.MENU, EDemoKind.TESTBED,
                    "The menu of the demo: the registered scenes, filtered, sorted and described."),
            scene(JavaPlatformer2D.class, JavaPlatformer2D::new, EDemoGroup.GAMES, EDemoKind.SAMPLE_GAME,
                    "The sample game of the entities in Java: rooms of a Tiled world reached through a fade, their "
                            + "sky and hills in parallax, a wall that fades in front of the player, a lever, a door, "
                            + "a box on a plate, a gem. What each room remembers is saved."),
            scene(Duel2D.class, Duel2D::new, EDemoGroup.GAMES, EDemoKind.SAMPLE_GAME,
                    "A duel of two tanks on one screen: two players with the same actions, each on a half of the "
                            + "keyboard or on a gamepad, who join by firing. A countdown, rounds of three lives and "
                            + "bursts; a gamepad unplugged pauses the duel."),
            scene(Throw2D.class, Throw2D::new, EDemoGroup.GAMES, EDemoKind.SAMPLE_GAME,
                    "A throwing contest from its menu to its result: one to four players in turn, a light or a heavy "
                            + "projectile, a wind drawn for each throw and a ground that goes by. A game is played "
                            + "again in the same winds."),
            scene(Submarine2D.class, Submarine2D::new, EDemoGroup.GAMES, EDemoKind.SAMPLE_GAME,
                    "A dive of a minute and a half in a view that moves on by itself: open water, a dark cave whose "
                            + "rock the torpedoes dig, a large enemy. Its player chooses a picture that scrolls by "
                            + "pixels of the screen.", Submarine2D.ARGUMENTS),
            scene(Greenhouse2D.class, Greenhouse2D::new, EDemoGroup.GAMES, EDemoKind.SAMPLE_GAME,
                    "A greenhouse played in its menus: six hundred beds that scroll, planted and harvested in time, "
                            + "panels that open while the plants grow, orders to fill before the end of a season, two "
                            + "screens of options."),
            scene(GreenhouseMenu2D.class, GreenhouseMenu2D::new, EDemoGroup.GAMES, EDemoKind.SAMPLE_GAME,
                    "The greenhouses of the player: any number of saves in a list filled by the workers, the last one "
                            + "gone on with, a new one under a name, one played or deleted. The save played goes to "
                            + "the scene of the game."),
            scene(LuaPlatformer2D.class, LuaPlatformer2D::new, EDemoGroup.GAMES, EDemoKind.SAMPLE_GAME,
                    "The sample game of the entities in Lua: a room of Tiled made of scripts (a lever drawn by its "
                            + "tile opens doors, a platform on a route), a sword striking four ways, a dummy, a script "
                            + "read again as it runs. The game paused by a menu, stopped, slowed."),
            scene(LuaScripts2D.class, LuaScripts2D::new, EDemoGroup.ENGINE, EDemoKind.TESTBED,
                    "Scripts in Lua 5.4: squares placed at each tick by a script that requires another one and "
                            + "calls a function of Java, those that fail or never end stopped and shown. A workshop "
                            + "of Tiled made of scripts, repeated tiles and steam.")
                    .zone("orbits", "Orbits: squares placed by a script at each tick, a turn told to Java")
                    .zone("factory", "Factory: belts of any length, a door sliding into its walls, steam that fills "
                            + "rooms"),
            scene(PhysicsCrates2D.class, PhysicsCrates2D::new, EDemoGroup.GAMES, EDemoKind.TESTBED,
                    "The arcade 2D physics, the display at the pixel and the follow camera in a window of 480 x 270, "
                            + "its scale, rounding and borders switched, platforms on routes. The scenario of the "
                            + "acceptance test replays, then the scene is a sandbox of edited tiles."),
            scene(Stress2D.class, Stress2D::new, EDemoGroup.STRESS, EDemoKind.STRESS,
                    "Measure of the 2D drawing, one load at a time: thousands of turning rectangles, vector shapes, "
                            + "a mix like in a game, SVG files, particles, or a world of every renderer for the "
                            + "culling. "
                            + "The render time, the draw calls and the draws culled are shown."),
            scene(DevTools2D.class, DevTools2D::new, EDemoGroup.DEV_TOOLS, EDemoKind.TESTBED,
                    "The development tools in one world: a command of the scene, a feed of the console, the "
                            + "arguments a scene declares, the debug drawings of a view and the screenshots. Each "
                            + "tool is a zone, with what it writes in it.", DevTools2D.ARGUMENTS)
                    .zone("commands", "Scene command: spawn creates shapes in the zone, at a place of the world or "
                            + "at random")
                    .zone("console", "Console feed: lines of every type written in the console at a regular pace")
                    .zone("arguments", "Scene arguments: the words a scene declares, completed and checked by the "
                            + "command scene")
                    .zone("debugdraw", "Debug drawings: each lifetime of a drawing, in the world and on the screen")
                    .zone("screenshot", "Screenshots: the whole window, or the region under a frame of the world at "
                            + "half its size"),
            scene(Tweaks2D.class, Tweaks2D::new, EDemoGroup.DEV_TOOLS, EDemoKind.TESTBED,
                    "Tweakable values in game: a square whose values are global tweaks written to data/tweaks.txt, "
                            + "and bouncing squares with their groups of values, monitors and buttons. The inspector "
                            + "window of the tweaks shows them all.")
                    .zone("values", "Values: a square whose speed, size, color, motion and label are tweaks, saved "
                            + "for the next start")
                    .zone("inspector", "Inspector: settings on several levels, squares with values, monitors and "
                            + "buttons"),
            scene(CollisionGrid2D.class, CollisionGrid2D::new, EDemoGroup.ALGORITHMS, EDemoKind.TESTBED,
                    "Collision2DGrid: obstacles sorted into the cells of a grid, only the ones near the rectangle "
                            + "that follows the mouse are tested. Grey: ignored, blue: tested, red: colliding."),
            scene(Materials2D.class, Materials2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED,
                    "What is under the renderers: materials and meshes shared by several renderers, the blend "
                            + "modes, custom renderers on a custom shader and the defines of the shaders. The "
                            + "counters show what the sharing saves.")
                    .zone("grid", "Shared material: a grid of sprites on one material, its texture and blend "
                            + "mode changed once")
                    .zone("colors", "Renderer values: rectangles on one material, each with its own color")
                    .zone("mesh", "Shared mesh: two renderers draw the same vertices")
                    .zone("blend", "Blend modes: the five modes over the same background")
                    .zone("custom", "Custom renderers: stars of a custom shader, with or without the depth test")
                    .zone("defines", "Shader defines: a define of an entry of shaders.json, a global define for "
                            + "every shader"),
            scene(Particles2D.class, Particles2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED,
                    "The 2D particles: effects read from files or built in Java, played once or emitting without end, "
                            + "lit or added to the dark, stopped by a grid, or left as marks on a ground that "
                            + "scrolls.")
                    .zone("ambient", "Ambient: a dust seen in the light alone, embers added to the dark, already "
                            + "running")
                    .zone("bursts", "Bursts: an impact at the click, an explosion of debris, a flash and smoke")
                    .zone("grid", "Grid: drops that splash, balls that bounce, a one-way slab, half cells")
                    .zone("marks", "Marks: tracks and debris left on a ground that scrolls under a vehicle")
                    .zone("code", "Code: an effect built in Java, its shape and its behavior written by the demo"),
            scene(Effects2D.class, Effects2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED,
                    "Every 2D effect together, played alone: knights that flash, particles, marks on a ground that "
                            + "scrolls, lights, a chain of full screen effects between two moods. Their numbers go "
                            + "up to the scale of a game."),
            scene(Game3D2D.class, Game3D2D::new, EDemoGroup.RENDERING_3D, EDemoKind.TESTBED,
                    "A 2D animated slime drawn in a 3D scene, next to a textured cube, with a free camera."),
            scene(Gamepads2D.class, Gamepads2D::new, EDemoGroup.INPUT, EDemoKind.TESTBED,
                    "What SDL gives of each gamepad: model, capabilities, the buttons held by their label, rumble "
                            + "presets that combine, the sensors, the light, the touchpad. Up to four players "
                            + "move their square with the sticks, on a fixed interface.")
                    .zone("pads", "Gamepads: model, capabilities, buttons held by their label, rumble, sensors")
                    .zone("sensors", "Sensors: a crosshair moved by the gyroscope, the fingers of the touchpad")
                    .zone("players", "Players: one square per player, moved by the sticks, bigger with the right "
                            + "trigger"),
            scene(GUIWidgets2D.class, GUIWidgets2D::new, EDemoGroup.GUI_SOUND, EDemoKind.TESTBED,
                    "The widgets of the GUI on a fixed interface: a selector, sliders, a square that goes back and "
                            + "forth and shakes. A text field takes the focus of the window from the scene, a group "
                            + "moves the selection through two panels.")
                    .zone("widgets", "Widgets: a selector of the tweening, sliders of size and shake amplitude, "
                            + "a moving square")
                    .zone("svg-gui", "SVG GUI: buttons in four states of one SVG, nine-slice, icons, SVG rows, "
                            + "pixel art, long labels")
                    .zone("textfield", "Text field: the focus, the changes, the submissions, the key that gave the "
                            + "focus back")
                    .zone("menu", "Menu: a column of texts, an entry disabled, one hidden, the sounds of a move and "
                            + "a validation")
                    .zone("navigation", "Navigation: a group of every widget over two panels, by keys, gamepad or "
                            + "mouse")
                    .zone("screens", "Screens: a menu, its options and a confirmation, a game that goes on, rolling "
                            + "texts, slides, a batch"),
            scene(Inputs2D.class, Inputs2D::new, EDemoGroup.INPUT, EDemoKind.TESTBED,
                    "The inputs of the game as a scene sees them: each action tick by tick, each axis, the keys "
                            + "held with their label in the layout of the system and the text typed. Real keys, "
                            + "gamepads and simulated inputs all show, and two players on the same actions.")
                    .zone("actions", "Actions: held, presses and releases with their tick, value, simulated; "
                            + "time held, time without input")
                    .zone("axes", "Axes: the value of each axis, from the keys, the sticks or the simulated inputs")
                    .zone("keyboard", "Keyboard: the keys held, their position and their label in the layout of "
                            + "the system, the text typed")
                    .zone("players", "Players: the same actions read for each, their half of the keyboard and "
                            + "their gamepad")
                    .zone("controls", "Controls: the inputs the player gives to three actions, the last change, and "
                            + "the page to change them"),
            scene(Network2D.class, Network2D::new, EDemoGroup.ENGINE, EDemoKind.TESTBED,
                    "A TCP server and its client in the same game, on localhost and a free port: each side sends a "
                            + "message, and the log shows what the other one received."),
            scene(Pathfinding2D.class, Pathfinding2D::new, EDemoGroup.ALGORITHMS, EDemoKind.TESTBED,
                    "The graphs of a grid of walls painted with the mouse: the shortest path between two cells, and "
                            + "the graph reduced to its intersections.")
                    .zone("paths", "Shortest path: Dijkstra or A* between a start and an end, around the walls")
                    .zone("reduced", "Reduced graph: the intersections of the corridors and the links between them"),
            scene(Reference3D.class, Reference3D::new, EDemoGroup.REFERENCES, EDemoKind.REFERENCE,
                    "Reference scene of the image tests, do not change it without generating its references again: "
                            + "lit cubes, a Phong material and a texture, still."),
            scene(ReferenceColorSpace2D.class, ReferenceColorSpace2D::new, EDemoGroup.REFERENCES, EDemoKind.REFERENCE,
                    "Reference scene of the image tests, do not change it without generating its references again: "
                            + "the same picture in linear (left) and gamma (right), a ramp of greys, alpha "
                            + "blends, a filtered texture and a text, still."),
            scene(ReferenceLighting2D.class, ReferenceLighting2D::new, EDemoGroup.REFERENCES, EDemoKind.REFERENCE,
                    "Reference scene of the image tests, do not change it without generating its references again: "
                            + "the 2D light and its shadows, its light faded in the occluders, dark or lit whole, "
                            + "still."),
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
            scene(Resources2D.class, Resources2D::new, EDemoGroup.RESOURCES, EDemoKind.TESTBED,
                    "The resources and their loading in one world: the sources a file is served from, a picture "
                            + "read from several files, the fallbacks of resources that can't be used. Big textures "
                            + "load while the scene runs, and the next scene is preloaded.")
                    .zone("sources", "Sources: a texture of the game replaced by the demo, one only in the demo, the "
                            + "sources of files")
                    .zone("layers", "Layered picture: a character made of stacked layers, each read from its own file")
                    .zone("fallbacks", "Fallbacks: unknown or broken texture, shader, animation, font and sound, "
                            + "created on demand")
                    .zone("loading", "Loading in game: six big generated textures sent to the GPU by strips while a "
                            + "square keeps turning")
                    .zone("preload", "Preload: the batches of the next scene loaded in advance, no loading screen "
                            + "then"),
            scene(RopeSimulation2D.class, RopeSimulation2D::new, EDemoGroup.VECTOR, EDemoKind.TESTBED,
                    "A rope simulation driven by the mouse."),
            scene(ScreenEffects2D.class, ScreenEffects2D::new, EDemoGroup.SCREEN_EFFECTS_2D, EDemoKind.TESTBED,
                    "The full screen effects of a scene: a grading, a vignette, a blur, a flash and a shake over a "
                            + "landscape. Two presets fade from one to the other, under an interface left untouched.")
                    .zone("landscape", "Landscape: flat colors, greys, lines of a pixel and a texture under the "
                            + "whole chain")
                    .zone("bloom", "Bloom: signs, greys around the threshold, lone pixels, a lamp, draws that glow by "
                            + "themselves"),
            scene(Lighting2D.class, Lighting2D::new, EDemoGroup.LIGHTING_2D, EDemoKind.TESTBED,
                    "The 2D lighting: point lights added into a light image read by the 2D shaders, under an "
                            + "ambient light, stopped by the occluders. Each draw receives all the light, the ambient "
                            + "alone or none; a game writes its own lights.")
                    .zone("points", "Point lights: radial falloff, a textured pattern, an intensity above 1, colors")
                    .zone("receptions", "Receptions: FULL, AMBIENT and NONE under a moving light, a fixed text unlit")
                    .zone("glow", "Glow: lights drawn again in the air over black, a dark gradient for the dither")
                    .zone("map", "Map: light objects made by the factory, a lamp carried by a moving platform")
                    .zone("shadows", "Shadows: torches stopped by walls, a door, a moving platform; an oval lamp, its "
                            + "shadows soft")
                    .zone("cutout", "Cutout: wall, floor and bridge cut by a carried circle, solid, "
                            + "shadowed; planks; a dark room")
                    .zone("scripts", "Scripts: Lua lever lighting a lamp, opening a door, lowering a flame torch; stone of a cutout")
                    .zone("custom", "Custom: a cone and a turned occluder of the game, a window shaft, animated "
                            + "patterns, a lit shader")
                    .zone("edges", "Edges: a shape turned by the mouse before a cone or a point, "
                            + "faded, dark or lit whole")
                    .zone("scale", "Scale: hundreds of shadowed torches on ten screens, doors, platforms, "
                            + "an actor through hollow walls"),
            scene(Sprites2D.class, Sprites2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED,
                    "The first things a 2D game draws, all through the 2D batch: a tile map and a texture atlas, "
                            + "animated sprites and an export of Aseprite, texts and the debug renderers. A camera "
                            + "moves freely over them.")
                    .zone("tiles", "Tiles: a tile map with animated tiles and a texture atlas packed at the init")
                    .zone("animations", "Animations: slimes of one animation set, scaled, flipped and turned")
                    .zone("aseprite", "Aseprite: a knight on its round, its state machine, events, points and boxes")
                    .zone("flash", "Flashes: sprites that turn white or blink red, by a component or by hand")
                    .zone("scrolling", "Scrolling: a repeated ground and the prints left on it, a region of an atlas, water")
                    .zone("gauges", "Gauges: bars filled each way, a region of an atlas around its center, a dark image")
                    .zone("texts", "Texts: the padding around a text, a paragraph wrapped at a width, sizes, the pixel art font")
                    .zone("debug", "Debug renderers: nodes, the edges of a graph and a matrix of values"),
            scene(Scene3D.class, Scene3D::new, EDemoGroup.RENDERING_3D, EDemoKind.TESTBED,
                    "The 3D scene: cubes, crates and models lit by directional, point and spot lights, and a "
                            + "heightmap. Linear and gamma lighting compare side by side.")
                    .zone("cubes", "One light: cubes of a color, a material, a texture, crates with a moving "
                            + "displacement, a sphere")
                    .zone("lights", "Lights: crates lit by a directional light, a point light, then several at once")
                    .zone("models", "Models: stall.obj and the backpack loaded by Assimp, lit by colored lights")
                    .zone("terrain", "Terrain: a heightmap colored by its height"),
            scene(Services2D.class, Services2D::new, EDemoGroup.ENGINE, EDemoKind.TESTBED,
                    "The services of the engine in one world: each service and its plugin, the sound in use, a "
                            + "service of the demo, then the presence of the player on Discord.")
                    .zone("services", "Services: their order of creation, their plugins, the sound, the ticks "
                            + "counted, a web page")
                    .zone("discord", "Discord: the state of the presence, a menu, a level with a party, a boss with "
                            + "a small image"),
            scene(Sound2D.class, Sound2D::new, EDemoGroup.GUI_SOUND, EDemoKind.TESTBED,
                    "Sounds to listen to on a fixed interface: the same sound in each supported format, more "
                            + "sounds than voices, variants of a sound, a music in a stream, placed sounds, a music in "
                            + "layers and the sounds of entities.")
                    .zone("formats", "Formats: the same sound in ogg, wav, mp3 and flac, played when the mouse "
                            + "enters its line")
                    .zone("voices", "Voices: chimes beyond the voices of the engine, bursts, pause of the game, "
                            + "pitch")
                    .zone("variants", "Variants: steps drawn among several files, hits and loops limited by their "
                            + "description")
                    .zone("stream", "Stream: a long music decoded while it plays, its loop points, a click to move "
                            + "in it")
                    .zone("positional", "Placed sounds: chimes in a map, one follows a target; four listeners, "
                            + "strength of the pan")
                    .zone("music", "Music: layers and their mixes, a music made by the code, a circle that beats "
                            + "with it")
                    .zone("entities", "Entities: sound objects of Tiled, scripts in Lua, a room left"),
            scene(SoundMap2D.class, SoundMap2D::new, EDemoGroup.GUI_SOUND, EDemoKind.TESTBED,
                    "Hundreds of placed sounds in a map of six screens, heard from a character, the camera or a "
                            + "walker in Lua. The music goes on in Sound2D and back.")
                    .zone("map", "Map: rivers, fires and wind of Tiled, walkers in Lua, sounds launched by the code")
                    .zone("crowd", "Crowd: more sounds in range than the voices of the engine")
                    .zone("group", "Group: three sounds played together, their volumes set by the place of the character")
                    .zone("curve", "Falloff: the same fire with the falloff by default and with one of the demo"),
            scene(TerrainGeneration3D.class, TerrainGeneration3D::new, EDemoGroup.RENDERING_3D, EDemoKind.TESTBED,
                    "A generated terrain seen with a free camera."),
            scene(SaveSlots2D.class, SaveSlots2D::new, EDemoGroup.RESOURCES, EDemoKind.TESTBED,
                    "What the player keeps, in its folder: the saves of a game in slots, written on a worker "
                            + "atomically, read again even damaged; options and achievements found again at the next run.")
                    .zone("slots", "Save slots: written, damaged, of an old version converted, of a later one refused")
                    .zone("options", "Options: one of each type, kept at each change, given back their default")
                    .zone("achievements", "Achievements: unlocked by the code, by a counter and by a fact; suspended; listed")
                    .zone("ground", "Ground: tiles dug and filled again, those changed kept in the save of the slot"),
            scene(Vector2D.class, Vector2D::new, EDemoGroup.VECTOR, EDemoKind.TESTBED,
                    "The vector drawing of the engine in one world: shapes with smooth edges, strokes, points, "
                            + "lines, filled paths, curves and dashes, then SVG files with their gradients, clips and "
                            + "elements. The mouse over a drawing names its renderer.")
                    .zone("shapes", "Shapes: each shape filled with a stroke, stroke only and textured, over a grid")
                    .zone("strokes", "Strokes: inside, centered or outside, corners, a turning shape, sharp edges")
                    .zone("points", "Points: round and square ones, a wave moved at each frame")
                    .zone("lines", "Lines: each join and cap, a closed star, a hairline, arrows, concave polygons")
                    .zone("paths", "Paths: letters with holes, a ring, both fill rules, overlapping circles, crossed "
                            + "edges")
                    .zone("curves", "Curves: a spiral of cubic curves, flattened finer at each zoom")
                    .zone("dashes", "Dashes: moving along a circle, a polyline and a polygon, a dashed arrow")
                    .zone("svg", "SVG files: a level of detail per size, a turn, mirrors, currentColor, opacity, "
                            + "non-scaling strokes")
                    .zone("gradients", "Gradients: linear and radial, spread methods, a focus, on a stroke, in a "
                            + "faded group")
                    .zone("clips", "Clip paths: turned, nested, evenodd, on strokes; strokes blended once")
                    .zone("elements", "SVG elements: one file in three states, an arm waving, colors, a tint under the "
                            + "mouse, an alert")
                    .zone("svg-texture", "SVG in texture next to vector: a faded group exact, a coin, a waving arm")
                    .zone("instances", "SVG geometry of a renderer: a logo drawing itself, marching ants, a progress "
                            + "bar, a clipped arm")
                    .zone("smil", "SVG animations of the file: a spinner, a ship on its track, bouncing dots, a morph, "
                            + "a gradient")
                    .zone("exports", "Real exports: icons of Inkscape and Figma in vector and texture, a layer shown or "
                            + "hidden"),
            scene(WaveFunctionCollapse2D.class, WaveFunctionCollapse2D::new, EDemoGroup.ALGORITHMS, EDemoKind.TESTBED,
                    "A map generated by the Wave Function Collapse algorithm from the rules of a tile set."),
            scene(Windows2D.class, Windows2D::new, EDemoGroup.WINDOWS, EDemoKind.TESTBED,
                    "The windows of one process in one world: the display modes and options, a dialog, a tool "
                            + "window and a second context, then a second engine on the same thread.")
                    .zone("modes", "Display modes: windowed, exclusive fullscreen, borderless, border, options of "
                            + "the player")
                    .zone("windows", "Windows: a modal dialog, a tool window drawing the same square, a second "
                            + "context")
                    .zone("engines", "Engines: a second engine of the demo in its own window, on the same thread"));

    private DemoScenes() {}

    // Called by DemoPlugin.register
    public static void Register(EngineRegistry registry) {
        for (Entry<?> entry : ALL)
            entry.register(registry);
    }

    // Asks the scene manager for the menu of the demo, like setNewScene: the only place a scene names the menu
    public static void OpenMenu(SceneManagerInterface sceneManager) {
        sceneManager.setNewScene(new Menu2D(), new String[]{});
    }

    /**
     * The class name relative to the package of the scenes (sub.MyScene), the full name for a class
     * outside of it: the name shown by the menu and the key of the dates of SceneHistory.
     */
    public static String RelativeName(Class<?> type) {
        String prefix = DemoScenes.class.getPackageName() + ".";
        return type.getName().startsWith(prefix) ? type.getName().substring(prefix.length()) : type.getName();
    }

    // The paths of the scenes (sprites2d, sub.myscene), sorted: what the command scene accepts for them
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
