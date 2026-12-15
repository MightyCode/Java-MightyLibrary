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
            scene(MenuScene.class, MenuScene::new, EDemoGroup.MENU, EDemoKind.TESTBED, "The menu of the demo: the registered scenes, filtered, sorted and described."),
            scene(EntitiesScene2D.class, EntitiesScene2D::new, EDemoGroup.GAMES, EDemoKind.SAMPLE_GAME, "The entities of the engine (EntityWorld) in rooms made with Tiled, in a window of 480 x 270 virtual pixels scaled by a whole factor, tiles of 16 pixels. A lever opens a door (a link of the map, a signal), a box on a pressure plate opens a gate through the bus of signals, a box is carried above the head (attached to the player), a walker is made again at each entry, a gem taken is not made again (removed for good), the exit leads to the next room and back: what a room remembers is written in the data of the player (entities.json). Arrows / WASD run and jump, E pulls a lever or picks up and drops a box, R makes the room new again, G draws the entities, the bodies and the camera. Commands: entities list, entities info, entities state, entities signal, entities draw."),
            scene(Combat2D.class, Combat2D::new, EDemoGroup.GAMES, EDemoKind.TESTBED, "The generic combat of the entities (entities.combat): hitboxes and hurtboxes filtered by the categories of collision, one hit per entity and per activation, knockback set once on the body, invincibility. A tour replays at the start, a key of the player takes the hand: the player of Java runs (J L), jumps (I) and strikes up, left, down and right (T F G H) with a hitbox activated for each strike; an enemy of Lua hurts it on contact (a hitbox that repeats, spaced by the invincibility of the player), is knocked back and blinks while invincible; a lever of Lua struck opens a door (onHit, a topic of the bus); a dummy of Lua strikes with the boxes of its frames (demoDummy.anim), its direction flipped with them. The boxes are drawn (Tab). Commands: combat, combat hit <entity> [damage] [dx dy], entities list."),
            scene(LuaPlatformer2D.class, LuaPlatformer2D::new, EDemoGroup.GAMES, EDemoKind.SAMPLE_GAME, "The sample game of the entities in Lua: a room of "
                    + "Tiled (luaPlatformerRoom.tmj) whose every object is an entity of a script named by its class "
                    + "(scripts/demo/platformer), the player included (body, sword, hurtbox and animation declared, "
                    + "actions read by the module input). The player pulls a lever (onInteract, Lua to Lua) or strikes "
                    + "it (onHit); the lever plays its clip, a spark at its event, a sound, and sends its state to its "
                    + "door, which plays its transition (a puff of smoke, the camera shakes), lets the player through "
                    + "once open and says so on a topic: the enemy behind it starts its patrol. The gate lever and the "
                    + "gate keep their state (property Saved, luaPlatformer.json): the exit makes the room again and "
                    + "they are found as left, without animation, sound nor signal; the once lever and its shutter, "
                    + "which closes by itself, start again. Also in the room: a turret whose shots (self:spawn) end in a "
                    + "spark (self:effect), with a monitor and a button in the tweak window; a crate the player pushes "
                    + "(components.body); a zone that counts the entities in it into self.counter, a component of the "
                    + "demo it declares (components.counter). R makes the room new, G draws the entities and the "
                    + "bodies; edit scripts/demo/platformer/lever.lua while it runs: the levers keep their state and "
                    + "run the new code (its version shown). The command brokenlever (declared by the player script) "
                    + "makes a lever whose script fails when pulled: disabled, its error shown, the room goes on. A D "
                    + "/ arrows run, space jumps, E pulls, X strikes; the camera follows the player. Commands: lua "
                    + "reload demo/platformer/lever, tweak window, entities list, lua info."),
            scene(GameTime2D.class, GameTime2D::new, EDemoGroup.GAMES, EDemoKind.TESTBED, "The time of the game (GameTime.game(), a Clock): ESC opens a pause menu: the worlds of entities and physics, the scripts and their waits, the ticking sound under the gain node noise (ISoundService.setNodeFollowsGameTime) and the rumble stop, while the menu pulses in real time (GameTime.RealTime) and the music and the free camera go on. A click on a crate freezes the game for 0.1 s (Clock.freeze, a hit stop) and rumbles. 1 2 3 4 set the scale of the game to 0.25, 0.5, 1, 2: the crates (scripts/demo/timejumper.lua) jump as high at every scale, the physics cutting the time into fixed steps (saccaded at a low scale), the blue blocks swing in their update with a scaled dt (timeswing.lua). P pauses the green row alone: its worlds follow a child of the time of the game (Clock.child). Commands: time, time pause, time step 3, time scale 0.5, time freeze 0.5, physics."),
            scene(LuaScripts2D.class, LuaScripts2D::new, EDemoGroup.ENGINE, EDemoKind.TESTBED, "Scripts in Lua 5.4: six squares placed at each tick by the function position(index, time) of scripts/demo/orbits.lua (two values returned), which requires scripts/demo/shapes.lua and calls demo.bounce(index), a function of Java registered by the plugin of the demo, at each new turn of a square. F calls a script that fails, L one that never ends, stopped by the budget of instructions of a call (tweak scripting.budget): the error is shown and logged, the scene goes on. The status shows the calls in each direction and the time spent in Lua per tick, and the memory of the state. Commands: lua info, lua eval, lua gc, reload ScriptData demo/orbits."),
            scene(AnimationEvents2D.class, AnimationEvents2D::new, EDemoGroup.GAMES, EDemoKind.TESTBED, "The animations read from an export of Aseprite (knight.aseprite.json, sheet and JSON): the tags make the clips, the slices the origin, the point hand and the boxes hurt and hit, the layer events the events of the frames. An entity plays them through an AnimationComponent driven by an AnimationStateMachine: idle, walk while Left or Right is held (turned by the flip), attack on Space back to idle at the end of its clip. The events reach the entity and are listed with their frame; G switches the drawing of the points (crosses) and boxes, T a tint (drawn in the batch). The arrows move the knight: no free camera. Commands: anim sets, anim entity knight, anim draw on|off."),
            scene(PhysicsCratesScene.class, PhysicsCratesScene::new, EDemoGroup.GAMES, EDemoKind.TESTBED, "The basic 2D physics, the display at the pixel and the follow camera together, in a window of 480 x 270 virtual pixels scaled by a whole factor, tiles of 16 pixels. At the start a script replays the scenario of the acceptance test: three crates on a horizontal platform and two on a vertical one, a fast player (15 tiles per second) pushes a stack, then the top crate alone from a step, jumps through a one-way platform, takes a knockback, carries a crate followed by the camera; a press crushes a crate. R replays it, the arrows take the hand: then a sandbox. In that window: arrows / WASD run and jump, Down drops through, E picks up and drops, K knockback, F grabs the grating; click a solid tile, right click a one-way tile, Shift to empty, C and P add a crate and a platform; Tab changes the target of the camera, X shakes it, G draws the follow and the physics. Commands: physics, camera follow, tweak list demo:crates."),
            scene(BatchRenderers2D.class, BatchRenderers2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED, "The renderers that go through the 2D batch: wrapped texts, a tile map larger than the screen under a moving camera (only the visible tiles are written), animations and the debug renderers (nodes, graph, matrix). M changes the mode of the batch to compare the pictures; the camera follows a path until Space stops it or you move it (Z Q S D, arrows, right drag, wheel)."),
            scene(BatchStress2D.class, BatchStress2D::new, EDemoGroup.STRESS, EDemoKind.STRESS, "Measure of the 2D drawing: N textured and colored rectangles, turning, or after F the seven vector shapes of the engine mixed, or after F again a mix like in a game (animated slimes and tiles of one atlas, shapes with strokes, texts). Page Up doubles N, Page Down halves it, M changes the mode of the 2D batch, O sorts the draws by state; the render time and the draw calls are shown."),
            scene(ViewCulling2D.class, ViewCulling2D::new, EDemoGroup.STRESS, EDemoKind.STRESS, "The view culling of the 2D draws: a world twenty screens large filled with every batched renderer, a camera to move (Z Q S D, arrows, right drag), zoom (wheel, + -) and turn (Q E). C turns the culling off and on, I reduces its test zone by 200 pixels, B draws the box of each draw, F freezes the boxes of the views; the counters show the draws tested, culled and without box."),
            scene(Tweaks2D.class, Tweaks2D::new, EDemoGroup.DEV_TOOLS, EDemoKind.TESTBED, "Tweakable values in game: a square whose speed, size, color and motion are global tweaks (demo:tweaks.*) and whose label is a tweak of its group (mover.label). In the console (key left of 1): tweak list demo:tweaks, tweak set demo:tweaks.motion circle, tweak changes; the values changed go to data/tweaks.txt and are back at the next start (debug mode)."),
            scene(TweakInspector2D.class, TweakInspector2D::new, EDemoGroup.DEV_TOOLS, EDemoKind.TESTBED, "The inspector of the tweaks (console: tweak window): global settings on several levels (demo:inspector.physics, look, level) and bouncing squares, each with its group entities.mover (#2, #3...) of values, monitors (position, velocity, bounces) and buttons (respawn, freeze); the group level reloads the squares. Choose a node in the hierarchy, fold, search, drag the sliders, press the buttons."),
            scene(CollisionGridScene2D.class, CollisionGridScene2D::new, EDemoGroup.ALGORITHMS, EDemoKind.TESTBED, "Collision2DGrid: obstacles sorted into the cells of a grid, only the ones near the rectangle that follows the mouse are tested. Grey: ignored, blue: tested, red: colliding."),
            scene(CommandsScene2D.class, CommandsScene2D::new, EDemoGroup.DEV_TOOLS, EDemoKind.TESTBED, "A scene with its own command, spawn, that creates shapes. Open the console with the key left of 1 and try: spawn 3 --color red"),
            scene(ConsoleFeedScene.class, ConsoleFeedScene::new, EDemoGroup.DEV_TOOLS, EDemoKind.TESTBED, "Writes a line of every type in the console at a regular pace, to try scrolling, filters and selection while the log moves."),
            scene(SharedMaterial2D.class, SharedMaterial2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED, "Materials shared by renderers: a grid of sprites on one material (T changes its texture, B its blend mode), a color of their own for rectangles sharing one material, two renderers on one mesh, the five blend modes, and the stats counters."),
            scene(CustomRenderer2D.class, CustomRenderer2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED, "Custom geometry with a custom shader: stars drawn by a MeshRenderer subclass and by a Mesh of the scene. D toggles the depth test."),
            scene(ColorSpaceSplit2D.class, ColorSpaceSplit2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED, "The same 2D picture in linear (left half) and gamma (right half): a control ramp, alpha blends, a filtered texture and anti-aliased text. F7 has no effect here."),
            scene(ColorSpaceSplit3D.class, ColorSpaceSplit3D::new, EDemoGroup.RENDERING_3D, EDemoKind.TESTBED, "The same lit 3D scene in linear (left half) and gamma (right half) with the same camera: the lighting is softer on the left. WASD and the mouse move the camera."),
            scene(DebugDrawing2D.class, DebugDrawing2D::new, EDemoGroup.DEV_TOOLS, EDemoKind.TESTBED, "The debug drawings of a view, each lifetime: a cross and an arrow redrawn at each frame, a trail kept 3 seconds, a line while Space is held, a circle for 120 frames (C), a rectangle until removed (R), texts on the screen. Up and Down zoom; the command debugdraw switches them off and counts them."),
            scene(DisplayModesScene.class, DisplayModesScene::new, EDemoGroup.ENGINE, EDemoKind.TESTBED, "Windowed, exclusive fullscreen and borderless modes, a second window, the border and the resizing."),
            scene(DocumentationScene.class, DocumentationScene::new, EDemoGroup.RESOURCES, EDemoKind.TESTBED, "The reference scene: read its source code, each step of the life of a scene and of its resources is explained."),
            scene(EngineServices2D.class, EngineServices2D::new, EDemoGroup.ENGINE, EDemoKind.TESTBED, "The services of the engine and their plugins (command services), the sound in use (OpenAL or silent) and the overlay of the tick_counter service of the demo, under the console."),
            scene(DiscordPresence2D.class, DiscordPresence2D::new, EDemoGroup.ENGINE, EDemoKind.TESTBED, "The presence of the player on Discord (DiscordPlugin, application of the demo): the state of the service on screen, 1 menu, 2 level with the elapsed time and a party of 1 to 4 (+ and - change its size), 3 boss with a small image, C clears the activity, E switches the presence off and on (the option of a player). Discord must run on this computer to see the profile follow; off under the test kit. Command: discord."),
            scene(FallbackScene.class, FallbackScene::new, EDemoGroup.RESOURCES, EDemoKind.TESTBED, "Resources that can't be used (unknown texture, missing file, unknown font or sound) are replaced by fallbacks instead of crashing the game."),
            scene(Game3D2D.class, Game3D2D::new, EDemoGroup.RENDERING_3D, EDemoKind.TESTBED, "A 2D animated slime drawn in a 3D scene, next to a textured cube, with a free camera."),
            scene(GamepadFeatures2D.class, GamepadFeatures2D::new, EDemoGroup.INPUT, EDemoKind.TESTBED, "What SDL gives of each gamepad: model, capabilities, the buttons held by their label, rumble presets that combine (SOUTH tap, EAST explosion that fades, WEST purr with NORTH impacts, shoulders the triggers, DPAD the scale), START the sensors and a crosshair moved by the gyroscope, RIGHT_STICK the color of the light, the fingers of a touchpad. Fixed interface, no camera. A virtual one: gamepad connect --type ps5."),
            scene(GamepadScene.class, GamepadScene::new, EDemoGroup.INPUT, EDemoKind.TESTBED, "One square per player, moved by the sticks of up to four gamepads, with the list of the buttons and axes."),
            scene(GLLoading.class, GLLoading::new, EDemoGroup.RESOURCES, EDemoKind.TESTBED, "Loads several big generated textures, sent to the GPU by strips with the time left in each frame, so the game keeps running."),
            scene(GUIWidgetsScene.class, GUIWidgetsScene::new, EDemoGroup.GUI_SOUND, EDemoKind.TESTBED, "Sliders, a selector, a shaking effect and a positional sound that follows a moving square."),
            scene(InputSimulationScene.class, InputSimulationScene::new, EDemoGroup.INPUT, EDemoKind.TESTBED, "The state of each action of the game tick by tick (held, presses, releases, value, simulated) and of each axis, from the keys, the gamepads or the commands input of the console, listed on the screen."),
            scene(KeyboardLayoutScene.class, KeyboardLayoutScene::new, EDemoGroup.INPUT, EDemoKind.TESTBED, "The keys held with their position and their label in the layout of the system (Z on the key W of an AZERTY keyboard), and the text typed."),
            scene(LayeredTexture2D.class, LayeredTexture2D::new, EDemoGroup.RESOURCES, EDemoKind.TESTBED, "A data read from several files with its own fallback: a character made of stacked layers, an unknown layered picture (blue stripes, not the checkerboard) and an unknown texture."),
            scene(MultiWindowScene.class, MultiWindowScene::new, EDemoGroup.ENGINE, EDemoKind.TESTBED, "Several windows: a dialog that blocks the main one, a tool window and a second context with its own scene."),
            scene(NetworkScene2D.class, NetworkScene2D::new, EDemoGroup.ENGINE, EDemoKind.TESTBED, "A TCP server and its client in the same game, on localhost and a free port: C sends a message from the client, V from the server, and the log shows what each side received."),
            scene(PathfindingScene2D.class, PathfindingScene2D::new, EDemoGroup.ALGORITHMS, EDemoKind.TESTBED, "Graph, Dijkstra and A*: paint walls with the mouse, move the start and the end, and see the shortest path."),
            scene(PixelPerfect2D.class, PixelPerfect2D::new, EDemoGroup.GAMES, EDemoKind.TESTBED, "Pixel-perfect display: a window of 480 x 270 virtual pixels scaled by a whole factor with borders, the world in tiles of 16 pixels (16 pixels per unit), a slime and the camera moving below the pixel with the camera rounded to the pixel, the cursor in units, a debug rectangle at the resolution of the window. In that window: M fit / integer, P rounding auto / off, B border color."),
            scene(PreloadScene.class, PreloadScene::new, EDemoGroup.RESOURCES, EDemoKind.TESTBED, "Loads the next scene in advance while this one runs, so Enter switches with a short loading screen."),
            scene(ReducedGraphScene2D.class, ReducedGraphScene2D::new, EDemoGroup.ALGORITHMS, EDemoKind.TESTBED, "ReducedGraph: the graph of the free cells of a grid reduced to its intersections (white), the cells between two of them drawn as one colored link. Paint or erase walls with the left click, the reduced graph is built again."),
            scene(Reference3D.class, Reference3D::new, EDemoGroup.REFERENCES, EDemoKind.REFERENCE, "Reference scene of the image tests, do not change it without generating its references again: lit cubes, a Phong material and a texture, still. WASD moves the camera, TAB frees the look."),
            scene(ReferenceColorSpace2D.class, ReferenceColorSpace2D::new, EDemoGroup.REFERENCES, EDemoKind.REFERENCE, "Reference scene of the image tests, do not change it without generating its references again: the same picture in linear (left) and gamma (right), a ramp of greys, alpha blends, a filtered texture and a text, still."),
            scene(ReferencePaths2D.class, ReferencePaths2D::new, EDemoGroup.REFERENCES, EDemoKind.REFERENCE, "Reference scene of the image tests, do not change it without generating its references again: vector paths with holes, a star under both fill rules, overlapping circles, a polygon whose edges cross, curves, thick strokes with each join and cap, dashes with an offset, still."),
            scene(ReferenceSVG2D.class, ReferenceSVG2D::new, EDemoGroup.REFERENCES, EDemoKind.REFERENCE, "Reference scene of the image tests, do not change it without generating its references again: the SVG files of the demo drawn as vectors, a coin at three sizes, tinted hearts, faded buttons, a turned gear, mirrored and stretched files, a dashed outline, still."),
            scene(ReferenceShapesText2D.class, ReferenceShapesText2D::new, EDemoGroup.REFERENCES, EDemoKind.REFERENCE, "Reference scene of the image tests, do not change it without generating its references again: texts of the fonts of the engine, the seven vector shapes, strokes, joins, caps and points, still."),
            scene(ReferenceSprites2D.class, ReferenceSprites2D::new, EDemoGroup.REFERENCES, EDemoKind.REFERENCE, "Reference scene of the image tests, do not change it without generating its references again: textures, animations on a fixed frame and a tile map, still."),
            scene(ResourceSourcesScene2D.class, ResourceSourcesScene2D::new, EDemoGroup.RESOURCES, EDemoKind.TESTBED, "The sources of the resources: a texture of the game folder replaced by the jar of the demo (same path), a texture added by the demo through its own textures.json, and the sources that have each file."),
            scene(RopeSimulation2D.class, RopeSimulation2D::new, EDemoGroup.VECTOR, EDemoKind.TESTBED, "A rope simulation driven by the mouse."),
            scene(Scene2D.class, Scene2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED, "The main 2D test scene: tile map, animations and texts."),
            scene(SceneArguments2D.class, SceneArguments2D::new, EDemoGroup.DEV_TOOLS, EDemoKind.TESTBED, "The arguments a scene declares for the command scene (SceneArguments): try scene SceneArguments2D 3 menuscene in the console, Tab completes the words, a wrong one is refused before the scene changes (scene SceneArguments2D 12). The words received are shown as typed.", SceneArguments2D.ARGUMENTS),
            scene(Scene3D.class, Scene3D::new, EDemoGroup.RENDERING_3D, EDemoKind.TESTBED, "The main 3D test scene: cubes and models lit by several lights, with a free camera."),
            scene(Scene3DBis.class, Scene3DBis::new, EDemoGroup.RENDERING_3D, EDemoKind.TESTBED, "A second 3D test scene with cubes and lights."),
            scene(ScreenshotScene2D.class, ScreenshotScene2D::new, EDemoGroup.DEV_TOOLS, EDemoKind.TESTBED, "Screenshot.request: P saves the whole window, O the region of the yellow frame at half its size, in screenshots/ of the folder of the player; the state of each request (waiting, written, failed) and its file are shown."),
            scene(SVGScene.class, SVGScene::new, EDemoGroup.VECTOR, EDemoKind.TESTBED, "The SVG files of the demo drawn as vectors in the 2D batch: a coin at four sizes, hearts tinted by their currentColor, faded buttons, a turning gear, mirrored and stretched files, a dashed outline whose cross keeps its width in pixels at every zoom, a row of linear and radial gradients computed per pixel (spread methods, focus, transforms, transparent stop, stroke, group opacity). The geometry of a file is built at the level of detail of its size on screen (top left: the level of the largest coin). Z Q S D or the arrows move the camera, the right button drags it, the wheel zooms."),
            scene(ShaderDefines2D.class, ShaderDefines2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED, "The defines of the shaders: two entries of shaders.json on the same files, one tinted by a define of its entry. D sets or removes a global define that inverts the colors (every shader is read again)."),
            scene(SoundFormatsScene.class, SoundFormatsScene::new, EDemoGroup.GUI_SOUND, EDemoKind.TESTBED, "The same sound in each supported format (ogg, wav, mp3, flac), played when the mouse enters its line."),
            scene(TerrainGeneration3D.class, TerrainGeneration3D::new, EDemoGroup.RENDERING_3D, EDemoKind.TESTBED, "A generated terrain seen with a free camera."),
            scene(SaveSlotsScene2D.class, SaveSlotsScene2D::new, EDemoGroup.RESOURCES, EDemoKind.TESTBED, "The data of the player: three save slots in saves/ of its folder, written on a worker atomically, read again, deleted (F5, F9, Delete)."),
            scene(TextFieldScene2D.class, TextFieldScene2D::new, EDemoGroup.INPUT, EDemoKind.TESTBED, "The TextField and the focus of the window: while the field has the focus, the scene sees no key."),
            scene(TextPaddingScene.class, TextPaddingScene::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED, "The padding of a Text, and a long text wrapped at the spaces with setMaxWidth."),
            scene(TiledMapScene2D.class, TiledMapScene2D::new, EDemoGroup.GAMES, EDemoKind.TESTBED, "A map made with Tiled (resources/tiled: map, tile set, crate template, project of classes), read by the Tiled reader: its tile layers drawn in slices, the crates of its object layer drawn between them (the grass of the front layer over them), falling on half tiles, quarters and thin one-way planks: the zones of the tiles are the boxes of the arcade grid, chosen by a rule on the classes of the tiles. R drops the crates again, G draws the physics and the point objects; command map info tiledRoom."),
            scene(TileMapReferences2D.class, TileMapReferences2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED, "The references of a tile map: the same map drawn nine times, one reference each (LeftUp, Up, None, RightDown...); the cross marks the position of each map, at its corner, the middle of its side or its center."),
            scene(TwoEnginesScene.class, TwoEnginesScene::new, EDemoGroup.ENGINE, EDemoKind.TESTBED, "Two engines with windows on one thread: L launches a second engine of the demo in its own window (menu with sounds); each window gets its own inputs, closing the second one stops it only."),
            scene(VectorPaths2D.class, VectorPaths2D::new, EDemoGroup.VECTOR, EDemoKind.TESTBED, "The vector paths: letters with holes, a ring, a star full under NON_ZERO and hollow under EVEN_ODD, overlapping circles, a spiral of curves flattened finer at each zoom by 2 (level of detail at the top left), thick strokes with each join, dashes moving along their lines, a polygon whose edges cross. Z Q S D or the arrows move the camera, the right button drags it, the wheel zooms."),
            scene(VectorShapes2D.class, VectorShapes2D::new, EDemoGroup.VECTOR, EDemoKind.TESTBED, "The vector shapes: smooth edges at every zoom and rotation, strokes inside, centered or outside, in world units or screen pixels, filled with a color or a texture. Wheel, Ctrl and Shift zoom, Alt + wheel turns the camera, Z Q S D or the right button move it, R resets it, X the unit of the strokes, W the anti-aliasing; the mouse over a shape names its renderer."),
            scene(WaveFunctionCollapse2D.class, WaveFunctionCollapse2D::new, EDemoGroup.ALGORITHMS, EDemoKind.TESTBED, "A map generated by the Wave Function Collapse algorithm from the rules of a tile set."),
            scene(WorldUnits2D.class, WorldUnits2D::new, EDemoGroup.RENDERING_2D, EDemoKind.TESTBED, "Units of the world under a camera of 16 pixels per unit, side by side: an emblem of 32 pixels (2 units), the same at 64 pixels declared at 32 pixels per unit in textures.json (2 units, finer), a text of 16 pixels of font, an SVG file of 64 pixels (4 units) and a map of tiles of 16 pixels, each with a label of 8 pixels."));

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
