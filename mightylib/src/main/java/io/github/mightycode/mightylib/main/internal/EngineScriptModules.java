package io.github.mightycode.mightylib.main.internal;

import io.github.mightycode.mightylib.achievements.internal.ScriptAchievements;
import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.entities.internal.BodyCallbacks;
import io.github.mightycode.mightylib.entities.internal.EntitiesAccess;
import io.github.mightycode.mightylib.entities.internal.ScriptTiles;
import io.github.mightycode.mightylib.entities.internal.SoundNodes;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputRegistry;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.options.internal.ScriptOptions;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeRayHit;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.saves.internal.ScriptSaves;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FollowCamera2DComponent;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.ShakeCamera2DComponent;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.internal.CameraFollowers;
import io.github.mightycode.mightylib.random.internal.ScriptRandom;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.Music;
import io.github.mightycode.mightylib.resources.sound.MusicData;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.sounds.IMusicService;
import io.github.mightycode.mightylib.sounds.ISoundListener;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.tweaks.internal.ScriptTweaks;
import io.github.mightycode.mightylib.utils.enginecommand.internal.ScriptCommands;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/**
 * The modules of the engine for the scripts (its plugin registers them as a game registers its own): tweaks,
 * commands, random, options, save, log, input, entities, tiles, sound, time, camera. One instance per engine: the actions met and the lists of the results are kept here (main thread).
 */
public final class EngineScriptModules {
    // Most names of categories given to a query of the module physics (optional arguments: no table read at each call)
    private static final int QUERY_CATEGORIES = 4;

    /** What the module sound plays, and with: the sound service and the sounds of the resources. */
    public interface ISounds {
        /** Null when there is none here. */
        ISoundService service();

        /** The sound of this name, {@code null} for none registered. */
        SoundData find(String name);
    }

    // The sounds of the engine of the thread
    private static final ISounds ENGINE_SOUNDS = new ISounds() {
        @Override
        public ISoundService service() {
            return SoundNodes.Service();
        }

        @Override
        public SoundData find(String name) {
            Engine engine = Engine.currentOrNull();
            return engine == null ? null : engine.resources().getResource(SoundData.class, name);
        }
    };

    /** What the module music plays. */
    public interface IMusics {
        /** {@code null} without one. */
        IMusicService service();

        /** Whether a music has this name, or a sound, which plays as a music. */
        boolean exists(String name);

        /** The description of this music, {@code null} until its files are loaded. */
        Music music(String name);
    }

    // The music of the engine of the thread
    private static final IMusics ENGINE_MUSICS = new IMusics() {
        @Override
        public IMusicService service() {
            Engine engine = Engine.currentOrNull();
            return engine == null || !engine.hasService(EngineServices.MUSIC) ? null : engine.music();
        }

        @Override
        public boolean exists(String name) {
            Engine engine = Engine.currentOrNull();
            return engine != null && (engine.resources().isExistingResource(MusicData.class, name)
                    || engine.resources().isExistingResource(SoundData.class, name));
        }

        @Override
        public Music music(String name) {
            Resources resources = Engine.current().resources();
            MusicData data = resources.isExistingResource(MusicData.class, name)
                    ? resources.getResource(MusicData.class, name) : null;
            return data == null || !data.isLoaded() ? null : data.music();
        }
    };

    // The actions of the scripts by the integer of their identifier (an array: no boxing at each read)
    private InputAction[] actions = new InputAction[64];
    // The entities of the last result of a query (cleared at each query)
    private final List<Entity> found = new ArrayList<>();
    // The bodies found by physics.bodiesIn, during its call
    private final List<ArcadeBody> bodies = new ArrayList<>();
    // What physics.rayCast met
    private final ArcadeRayHit hit = new ArcadeRayHit();
    // The inputs the module input reads: those of the current view, unless a test gives its own
    private final Supplier<IInputManager> inputs;
    private final ISounds sounds;
    private final IMusics musics;
    // The view whose 2D camera the module camera moves
    private final Supplier<IView> views;
    // The shakes of the scenes whose camera no follow moves, made at the first one
    private final Map<Scene, ShakeCamera2DComponent> shakes = new WeakHashMap<>();
    private final Vector2f center = new Vector2f();

    private EngineScriptModules(Supplier<IInputManager> inputs, ISounds sounds, IMusics musics,
                                Supplier<IView> views) {
        this.inputs = inputs;
        this.sounds = sounds;
        this.musics = musics;
        this.views = views;
    }

    public static void Register(ScriptingSection scripting) {
        Register(scripting, EngineScriptModules::ViewInputs, ENGINE_SOUNDS, ENGINE_MUSICS, Views::currentOrNull);
    }

    /** As the other one, with the music of the engine. */
    public static void Register(ScriptingSection scripting, Supplier<IInputManager> inputs, ISounds sounds,
                                Supplier<IView> views) {
        Register(scripting, inputs, sounds, ENGINE_MUSICS, views);
    }

    /**
     * @param inputs what the module input reads, null when there is none here
     * @param sounds what the module sound plays
     * @param musics what the module music plays
     * @param views  the view whose 2D camera the module camera moves, null when there is none here
     */
    public static void Register(ScriptingSection scripting, Supplier<IInputManager> inputs, ISounds sounds,
                                IMusics musics, Supplier<IView> views) {
        new EngineScriptModules(inputs, sounds, musics, views).register(scripting);
    }

    private void register(ScriptingSection scripting) {
        ScriptSignature message = ScriptSignature.of("").argument("message", EScriptType.STRING);
        ScriptTweaks.Register(scripting);
        ScriptCommands.Register(scripting);
        ScriptRandom.Register(scripting, () -> Engine.current().random());
        ScriptOptions.Register(scripting, () -> Engine.current().options());
        ScriptAchievements.Register(scripting, () -> Engine.current().achievements());
        ScriptSaves.Register(scripting, () -> Engine.current().saves(),
                () -> Engine.current().registrations().plugins());

        scripting.module("log")
                .function("debug", Described(message, "A line of the log at DEBUG (scripts), with the line of the "
                        + "script and its entity; nothing built when DEBUG is off"), call -> log(call, ELogLevel.DEBUG))
                .function("info", Described(message, "A line of the log at INFO (scripts), with the line of the "
                        + "script and its entity"), call -> log(call, ELogLevel.INFO))
                .function("warn", Described(message, "A line of the log at WARNING (scripts): a value of the game "
                        + "that is not expected"), call -> log(call, ELogLevel.WARNING))
                .function("error", Described(message, "A line of the log at ERROR (scripts): a bug; the script "
                        + "goes on"), call -> log(call, ELogLevel.ERROR));

        ScriptSignature action = ScriptSignature.of("").argument("action", EScriptType.SYMBOL)
                .optional("player", EScriptType.INTEGER);
        scripting.module("input")
                .function("held", Described(action, "The action is held (its full identifier: \"game:jump\"), by a "
                        + "player numbered from 0, by any device without player given").returns("held",
                        EScriptType.BOOLEAN), call -> call.result(readings(call).getState(action(call))))
                .function("pressed", Described(action, "The action began this tick, for a player or for any device")
                        .returns("pressed", EScriptType.BOOLEAN),
                        call -> call.result(readings(call).inputPressed(action(call))))
                .function("released", Described(action, "The action ended this tick, for a player or for any device")
                        .returns("released", EScriptType.BOOLEAN),
                        call -> call.result(readings(call).inputReleased(action(call))))
                .function("heldTime", Described(action, "Real seconds since the action began to be held, 0 when it is "
                        + "not (runs in a pause), for a player or for any device").returns("seconds",
                        EScriptType.NUMBER), call -> call.result(readings(call).heldTime(action(call))))
                .function("text", Described(action, "What to show the player for the action (\"Z\", \"Cross\", \"Left "
                        + "Shift + Tab\"), on the device they used last; \"\" if it has no name. A new string each time: "
                        + "keep it until textsVersion changes").returns("text", EScriptType.STRING),
                        call -> call.result(readings(call).text(action(call))))
                .function("textsVersion", ScriptSignature.of("A number that changes when the texts of the actions may "
                        + "have changed (another device, another gamepad), for a player or for any device")
                        .optional("player", EScriptType.INTEGER).returns("version", EScriptType.INTEGER),
                        call -> call.result(readings(call, 0).textsVersion()))
                .function("idleTime", ScriptSignature.of("Real seconds since the last input of any device in the "
                        + "window (key, button, stick, mouse), whoever plays").returns("seconds", EScriptType.NUMBER),
                        call -> call.result(inputs().idleTime()))
                .function("resetIdleTime", ScriptSignature.of("Counts idleTime from 0 again (the start of a scene that "
                        + "waits for the player)"), call -> inputs().resetIdleTime());

        scripting.module("entities")
                .function("find", ScriptSignature.of("The entity of this name in the world of the calling entity, "
                                + "nil for none").argument("name", EScriptType.SYMBOL)
                                .returnsOptional("entity", EScriptType.ENTITY),
                        call -> ScriptComponent.result(call, world(call).find(call.service()
                                .symbolName(call.symbol(0)))))
                .function("byScript", ScriptSignature.of("The entities of a script (its name: \"mechanisms/lever\") "
                                + "in the world of the calling entity, in their order of addition")
                                .argument("script", EScriptType.SYMBOL).returns("entities", EScriptType.ENTITIES),
                        this::byScript)
                .function("findIn", ScriptSignature.of("The entities whose box overlaps the area (units), in the "
                                + "world of the calling entity, in their order of addition")
                                .argument("x", EScriptType.NUMBER).argument("y", EScriptType.NUMBER)
                                .argument("width", EScriptType.NUMBER).argument("height", EScriptType.NUMBER)
                                .returns("entities", EScriptType.ENTITIES),
                        this::findIn)
                .function("spawn", ScriptSignature.of("Creates an entity of a script at this top left corner "
                                + "(units), in the world, the group, the layer and the depth of the calling entity "
                                + "(layer, depth, width and height of props instead): its table at once, its fields "
                                + "written before its init, its methods refused until it enters at the end of the "
                                + "update (of the next one when made in an init or an onRemoved); nil while the room "
                                + "of the calling entity is removed or its world cleared")
                                .argument("script", EScriptType.SYMBOL).argument("x", EScriptType.NUMBER)
                                .argument("y", EScriptType.NUMBER).optional("props", EScriptType.TABLE)
                                .returnsOptional("entity", EScriptType.ENTITY),
                        call -> {
                            world(call);
                            EntitiesAccess.scriptSpawns().spawn(call, ScriptComponent.callingEntity(call),
                                    call.service().symbolName(call.symbol(0)), (float) call.number(1),
                                    (float) call.number(2), call.table(3));
                        })
                .function("effect", ScriptSignature.of("Plays a clip of a set of animations once, the origin of its "
                                + "frames at this point (units), in the world, the group, the layer and the depth of "
                                + "the calling entity: an entity without script, removed at the end of the clip; "
                                + "nothing while the room of the calling entity is removed or its world cleared; "
                                + "options: scale (or scaleX, scaleY), flipX, flipY, layer, depth, speed (of the "
                                + "clip), velocityX, velocityY (units per second) or attachTo (an entity followed "
                                + "from this point)")
                                .argument("set", EScriptType.SYMBOL).argument("clip", EScriptType.SYMBOL)
                                .argument("x", EScriptType.NUMBER).argument("y", EScriptType.NUMBER)
                                .optional("options", EScriptType.TABLE),
                        call -> {
                            world(call);
                            EntitiesAccess.scriptSpawns().effect(call, ScriptComponent.callingEntity(call),
                                    call.service().symbolName(call.symbol(0)),
                                    call.service().symbolName(call.symbol(1)), (float) call.number(2),
                                    (float) call.number(3), call.table(4));
                        })
                .function("burst", ScriptSignature.of("Plays a particle effect once at this point (units), in the "
                                + "world, at the layer and the depth of the calling entity; nothing while the room "
                                + "of the calling entity is removed or its world cleared; options: layer, depth, "
                                + "rotation (degrees), scale (or scaleX, scaleY), tint (\"#rrggbb\"), clip (played "
                                + "instead of the one of the effect), region (index from 0), velocityX, velocityY "
                                + "(units per second, added to the particles)")
                                .argument("effect", EScriptType.SYMBOL).argument("x", EScriptType.NUMBER)
                                .argument("y", EScriptType.NUMBER).optional("options", EScriptType.TABLE),
                        call -> {
                            world(call);
                            EntitiesAccess.scriptSpawns().burst(ScriptComponent.callingEntity(call),
                                    call.service().symbolName(call.symbol(0)), (float) call.number(1),
                                    (float) call.number(2), call.table(3));
                        });

        ScriptTiles.Register(scripting);
        registerPhysics(scripting);
        registerSound(scripting);
        registerMusic(scripting);
        registerTime(scripting);

        scripting.module("camera")
                .function("shake", ScriptSignature.of("Shakes the 2D camera of the scene for this time, from these "
                                + "amplitudes (units; amplitudeY: amplitudeX when left out) down to 0")
                                .argument("seconds", EScriptType.NUMBER).argument("amplitudeX", EScriptType.NUMBER)
                                .optional("amplitudeY", EScriptType.NUMBER),
                        this::shake)
                .function("position", ScriptSignature.of("The center of the view of the 2D camera of the scene, "
                                + "units").returns("x", EScriptType.NUMBER).returns("y", EScriptType.NUMBER),
                        call -> {
                            camera(view()).getViewCenter(center);
                            call.result(center.x);
                            call.result(center.y);
                        });
    }

    // Physics

    private void registerPhysics(ScriptingSection scripting) {
        scripting.module("physics")
                .function("bodiesIn", ScriptSignature.of("The entities whose arcade body overlaps the area (units; a "
                                + "body that only touches it is not found) in the physics world of the calling "
                                + "entity, in the order of the world: the caller and the bodies without entity left "
                                + "out; up to " + QUERY_CATEGORIES + " names of collision categories looked for, all "
                                + "of them without any")
                                .argument("x", EScriptType.NUMBER).argument("y", EScriptType.NUMBER)
                                .argument("width", EScriptType.NUMBER).argument("height", EScriptType.NUMBER)
                                .optional("category", EScriptType.SYMBOL).optional("category2", EScriptType.SYMBOL)
                                .optional("category3", EScriptType.SYMBOL).optional("category4", EScriptType.SYMBOL)
                                .returns("entities", EScriptType.ENTITIES),
                        this::bodiesIn)
                .function("bodiesAt", ScriptSignature.of("The entities whose arcade body holds the point (units), as "
                                + "physics.bodiesIn: the caller and the bodies without entity left out; up to "
                                + QUERY_CATEGORIES + " names of collision categories looked for, all of them without "
                                + "any")
                                .argument("x", EScriptType.NUMBER).argument("y", EScriptType.NUMBER)
                                .optional("category", EScriptType.SYMBOL).optional("category2", EScriptType.SYMBOL)
                                .optional("category3", EScriptType.SYMBOL).optional("category4", EScriptType.SYMBOL)
                                .returns("entities", EScriptType.ENTITIES),
                        this::bodiesAt)
                .function("fits", ScriptSignature.of("Whether the area (units) overlaps no solid cell of the grid of "
                                + "the physics world of the calling entity, nor a solid box of a cell: one-way cells "
                                + "and the bodies are ignored, true without a grid")
                                .argument("x", EScriptType.NUMBER).argument("y", EScriptType.NUMBER)
                                .argument("width", EScriptType.NUMBER).argument("height", EScriptType.NUMBER)
                                .returns("fits", EScriptType.BOOLEAN),
                        call -> {
                            ArcadeWorld2D physics = physics(call);
                            try {
                                call.result(physics.fits((float) call.number(0), (float) call.number(1),
                                        (float) call.number(2), (float) call.number(3)));
                            } catch (IllegalArgumentException e) {
                                throw new ScriptException("physics.fits: " + e.getMessage());
                            }
                        })
                .function("crossesSolid", ScriptSignature.of("Whether something solid stands between two points "
                                + "(units) of the physics world of the calling entity: a solid cell of the grid, or a "
                                + "kinematic body that is not one-way; what the line starts in or ends in is not "
                                + "crossed, the actors and the one-way cells never count; up to " + QUERY_CATEGORIES
                                + " names of collision categories of the bodies that count, all of them without any")
                                .argument("fromX", EScriptType.NUMBER).argument("fromY", EScriptType.NUMBER)
                                .argument("toX", EScriptType.NUMBER).argument("toY", EScriptType.NUMBER)
                                .optional("category", EScriptType.SYMBOL).optional("category2", EScriptType.SYMBOL)
                                .optional("category3", EScriptType.SYMBOL).optional("category4", EScriptType.SYMBOL)
                                .returns("crosses", EScriptType.BOOLEAN),
                        call -> {
                            ArcadeWorld2D physics = physics(call);
                            int mask = categoryMask(call, 4, physics, "physics.crossesSolid");
                            try {
                                call.result(physics.crossesSolid((float) call.number(0), (float) call.number(1),
                                        (float) call.number(2), (float) call.number(3), mask));
                            } catch (IllegalArgumentException e) {
                                throw new ScriptException("physics.crossesSolid: " + e.getMessage());
                            }
                        })
                .function("rayCast", ScriptSignature.of("The first thing a ray meets between two points (units) of "
                                + "the physics world of the calling entity, all nil when it meets nothing: a solid "
                                + "cell of the grid, or a body, never the one of the caller; what the ray starts in "
                                + "and what is one-way are not met; up to " + QUERY_CATEGORIES + " names of collision "
                                + "categories of the bodies that stop it, all of them without any. Gives the point "
                                + "hit, the side of what is hit (left, right, top, bottom), and its entity (nil for "
                                + "the grid or a body without entity)")
                                .argument("fromX", EScriptType.NUMBER).argument("fromY", EScriptType.NUMBER)
                                .argument("toX", EScriptType.NUMBER).argument("toY", EScriptType.NUMBER)
                                .optional("category", EScriptType.SYMBOL).optional("category2", EScriptType.SYMBOL)
                                .optional("category3", EScriptType.SYMBOL).optional("category4", EScriptType.SYMBOL)
                                .returnsOptional("x", EScriptType.NUMBER).returnsOptional("y", EScriptType.NUMBER)
                                .returnsOptional("side", EScriptType.STRING)
                                .returnsOptional("entity", EScriptType.ENTITY),
                        this::rayCast);
    }

    // The physics world of the world of the calling entity
    private static ArcadeWorld2D physics(IHostCall call) {
        ArcadeWorld2D physics = world(call).physics();
        if (physics == null)
            throw new ScriptException("no physics world: the scene gives one to the world of the entities "
                    + "(EntityWorld.setPhysics)");
        return physics;
    }

    // Whether other bodies may be of the same entity: a part, or a body with parts
    private static boolean isInSet(ArcadeBody body) {
        if (body.attachedTo() != null)
            return true;
        ArcadeBodyComponent component = ((Entity) body.userData()).component(ArcadeBodyComponent.class);
        return component != null && !component.parts().isEmpty();
    }

    // The bits of the names of categories given from this argument, all of them without any
    private static int categoryMask(IHostCall call, int first, ArcadeWorld2D physics, String function) {
        CollisionCategories categories = physics.collisionCategories();
        int mask = 0;
        boolean named = false;
        for (int index = first; index < first + QUERY_CATEGORIES; ++index) {
            if (!call.has(index))
                continue;
            String name = call.service().symbolName(call.symbol(index));
            if (!categories.has(name))
                throw new ScriptException(function + ": unknown collision category '" + name
                        + "' (categories: " + String.join(", ", categories.names()) + ")");
            mask |= categories.bit(name);
            named = true;
        }
        return named ? mask : CollisionCategories.ALL_BITS;
    }

    private void bodiesIn(IHostCall call) {
        ArcadeWorld2D physics = physics(call);
        int mask = categoryMask(call, 4, physics, "physics.bodiesIn");
        try {
            physics.bodiesIn((float) call.number(0), (float) call.number(1), (float) call.number(2),
                    (float) call.number(3), mask, ownBody(call), bodies);
        } catch (IllegalArgumentException e) {
            throw new ScriptException("physics.bodiesIn: " + e.getMessage());
        }
        giveEntities(call);
    }

    private void bodiesAt(IHostCall call) {
        ArcadeWorld2D physics = physics(call);
        int mask = categoryMask(call, 2, physics, "physics.bodiesAt");
        try {
            physics.bodiesAt((float) call.number(0), (float) call.number(1), mask, ownBody(call), bodies);
        } catch (IllegalArgumentException e) {
            throw new ScriptException("physics.bodiesAt: " + e.getMessage());
        }
        giveEntities(call);
    }

    private void rayCast(IHostCall call) {
        ArcadeWorld2D physics = physics(call);
        int mask = categoryMask(call, 4, physics, "physics.rayCast");
        boolean met;
        try {
            met = physics.rayCast((float) call.number(0), (float) call.number(1), (float) call.number(2),
                    (float) call.number(3), mask, ownBody(call), hit);
        } catch (IllegalArgumentException e) {
            throw new ScriptException("physics.rayCast: " + e.getMessage());
        }
        if (!met) {
            for (int index = 0; index < 4; ++index)
                call.resultNone();
            return;
        }
        Object data = hit.body() == null ? null : hit.body().userData();
        hit.clear();
        call.result(hit.x());
        call.result(hit.y());
        call.result(BodyCallbacks.SideName(hit.side()));
        ScriptComponent.result(call, data instanceof Entity ? (Entity) data : null);
    }

    // The body of the calling entity, null without one
    private static ArcadeBody ownBody(IHostCall call) {
        ArcadeBodyComponent own = ScriptComponent.callingEntity(call).component(ArcadeBodyComponent.class);
        return own != null ? own.body() : null;
    }

    // The entities of the bodies a query found, but the calling one
    private void giveEntities(IHostCall call) {
        Entity caller = ScriptComponent.callingEntity(call);
        found.clear();
        try {
            for (int index = 0; index < bodies.size(); ++index) {
                Object data = bodies.get(index).userData();
                // Once for a body of several boxes, whose parts are bodies of the same entity
                if (data instanceof Entity && data != caller && !(isInSet(bodies.get(index)) && found.contains(data)))
                    found.add((Entity) data);
            }
            ScriptComponent.results(call, found);
        } finally {
            bodies.clear();
            found.clear();
        }
    }

    // Camera

    private IView view() {
        IView view = views.get();
        if (view == null)
            throw new ScriptException("camera: no view here");
        return view;
    }

    private static Camera2D camera(IView view) {
        try {
            return view.camera2D();
        } catch (IllegalStateException e) {
            throw new ScriptException("camera: the view has no 2D camera");
        }
    }

    // The follow of the camera shakes it; else a shake of the scene, made at the first one and updated by it
    private void shake(IHostCall call) {
        double seconds = call.number(0);
        if (!(seconds > 0))
            throw new ScriptException("camera.shake: a shake lasts more than 0 seconds, not " + seconds);
        float amplitudeX = (float) call.number(1);
        float amplitudeY = (float) call.number(2, amplitudeX);
        IView view = view();
        // An engine without window has no camera: a shake is only seen, so it does nothing there (a test of the
        // scripts of a game runs on)
        if (view instanceof Engine && ((Engine) view).isHeadless())
            return;
        Camera2D camera = camera(view);
        FollowCamera2DComponent follow = CameraFollowers.find(camera);
        if (follow != null) {
            follow.shake().shake((float) seconds, amplitudeX, amplitudeY);
            return;
        }
        if (!(view instanceof Scene))
            throw new ScriptException("camera.shake: the view is not a scene");
        Scene scene = (Scene) view;
        ShakeCamera2DComponent shake = shakes.get(scene);
        if (shake == null) {
            shake = new ShakeCamera2DComponent(camera);
            scene.addUpdatable(shake);
            shakes.put(scene, shake);
        }
        shake.shake((float) seconds, amplitudeX, amplitudeY);
    }

    // Time: the clocks of the engine of the script

    private static void registerTime(ScriptingSection scripting) {
        scripting.module("time")
                .function("now", ScriptSignature.of("The time of the game at the last tick, seconds since its start "
                        + "(stops in a pause and a freeze, scaled)").returns("seconds", EScriptType.NUMBER),
                        call -> call.result(time().currentTime()))
                .function("delta", ScriptSignature.of("Seconds the game moved at the last tick (0 in a pause or a "
                        + "freeze)").returns("seconds", EScriptType.NUMBER),
                        call -> call.result(time().deltaTime()))
                .function("real", ScriptSignature.of("The real time at the last tick, seconds since the start of "
                        + "the engine (never paused: menus)").returns("seconds", EScriptType.NUMBER),
                        call -> call.result(time().realTime()))
                .function("scale", ScriptSignature.of("Speed of the game: 1 normal, 0.5 half, 2 double")
                        .returns("scale", EScriptType.NUMBER), call -> call.result(time().game().scale()))
                .function("setScale", ScriptSignature.of("Sets the speed of the game from the next tick (0 or more: "
                        + "0.5 slow motion)").argument("scale", EScriptType.NUMBER), EngineScriptModules::setScale)
                .function("freeze", ScriptSignature.of("Stops the game for some real seconds from the next tick (a "
                        + "hit stop); overlapping freezes keep the longest").argument("seconds", EScriptType.NUMBER),
                        EngineScriptModules::freeze)
                .function("pause", ScriptSignature.of("Pauses the game from the next tick: the worlds, the sounds "
                        + "that follow it and the rumble stop; the scene and its menu go on. Pauses of different "
                        + "names (a full identifier: \"game:dialog\") add up: the game goes on once all are lifted")
                        .optional("name", EScriptType.SYMBOL),
                        call -> time().game().pause(pauseName(call, "time.pause")))
                .function("resume", ScriptSignature.of("Lifts the pause of this name from the next tick, without name "
                        + "the one of time.pause()").optional("name", EScriptType.SYMBOL),
                        call -> time().game().resume(pauseName(call, "time.resume")))
                .function("isPaused", ScriptSignature.of("The game is paused: by the pause of this name, by any without "
                        + "name").optional("name", EScriptType.SYMBOL).returns("paused", EScriptType.BOOLEAN),
                        call -> call.result(call.has(0) ? time().game().isPausedBy(pauseName(call, "time.isPaused"))
                                                        : time().game().isPaused()))
                .function("isFrozen", ScriptSignature.of("The game is frozen (time.freeze)").returns("frozen",
                        EScriptType.BOOLEAN), call -> call.result(time().game().isFrozen()));
    }

    private static GameTime time() {
        Engine engine = Engine.currentOrNull();
        if (engine == null)
            throw new ScriptException("time: no engine here");
        return engine.time();
    }

    // The optional first argument, the pause without name when left out
    private static Identifier pauseName(IHostCall call, String function) {
        if (!call.has(0))
            return Clock.DEFAULT_PAUSE;
        String name = call.service().symbolName(call.symbol(0));
        try {
            return Identifier.parse(name);
        } catch (IllegalArgumentException e) {
            throw new ScriptException(function + ": the name ->" + name + "<- is not an identifier (\"game:dialog\")");
        }
    }

    private static void setScale(IHostCall call) {
        double scale = call.number(0);
        if (!(scale >= 0) || scale > Float.MAX_VALUE)
            throw new ScriptException("time.setScale: the scale " + scale + " is not a number from 0 (1: normal)");
        time().game().setScale((float) scale);
    }

    private static void freeze(IHostCall call) {
        double seconds = call.number(0);
        if (!(seconds >= 0) || seconds > Float.MAX_VALUE)
            throw new ScriptException("time.freeze: the duration " + seconds + " is not a number of seconds from 0");
        time().game().freeze((float) seconds);
    }

    private void registerSound(ScriptingSection scripting) {
        scripting.module("sound")
                .function("play", PlayedOnce(ScriptSignature.of("Plays a sound once, heard everywhere, and forgets it "
                                + "(when every voice is busy, the lowest priority gives its own first, then the least "
                                + "loud sound, then the oldest; a sound played so has the priority of its description "
                                + "(.sound), normal without one). The volume and the pitch multiply those drawn from "
                                + "the description; without node, its own, else sfx, else the root. The sound is loaded "
                                + "with the script when its name is written in the call. The pan, from -1 (left) to 1 "
                                + "(right), gives it a side").argument("name", EScriptType.SYMBOL))
                                .optional("pan", EScriptType.NUMBER),
                        call -> playOnce(call, "sound.play", 1, false, 0, 0))
                .function("playAt", PlayedOnce(ScriptSignature.of("Plays a sound once at a point of the world, units, "
                                + "and forgets it: heard from the listener (sound.listen), nothing out of the range "
                                + "of its description (.sound), else of the width of the view")
                                .argument("name", EScriptType.SYMBOL).argument("x", EScriptType.NUMBER)
                                .argument("y", EScriptType.NUMBER)),
                        call -> playOnce(call, "sound.playAt", 3, true, call.number(1), call.number(2)))
                .function("listen", ScriptSignature.of("Hears the placed sounds of the scene from the middle of this "
                                + "entity, at each tick (from its last place once it left its world); without entity, "
                                + "from the center of the camera again").optional("entity", EScriptType.ENTITY),
                        this::listen);
        scripting.entityMethod(Entity.class, "playSound", PlayedOnce(ScriptSignature.of("Plays a sound once at the "
                                + "middle of the entity, where it is now, and forgets it: heard to its end even when "
                                + "the entity leaves (a death, a pickup); nothing while its room is removed or its "
                                + "world cleared. For a sound that lasts, declare components.sound")
                                .argument("name", EScriptType.SYMBOL)),
                (entity, call) -> {
                    if (EntitiesAccess.scriptSpawns().takesCreatedBy(entity))
                        playOnce(call, "playSound", 1, true, entity.x() + entity.width() * 0.5f,
                                entity.y() + entity.height() * 0.5f);
                });
    }

    private static ScriptSignature PlayedOnce(ScriptSignature signature) {
        return signature.optional("volume", EScriptType.NUMBER).optional("pitch", EScriptType.NUMBER)
                .optional("node", EScriptType.SYMBOL);
    }

    // The sound of the first argument; options: the index of the volume, then the pitch and the node
    private void playOnce(IHostCall call, String function, int options, boolean placed, double x, double y) {
        String name = call.service().symbolName(call.symbol(0));
        SoundData sound = sounds.find(name);
        if (sound == null)
            throw new ScriptException(function + ": the sound " + name + " is unknown");
        ISoundService service = sounds.service();
        if (service == null)
            throw new ScriptException(function + ": no sound here");
        float volume = (float) call.number(options, 1);
        if (!(volume >= 0) || Float.isInfinite(volume))
            throw new ScriptException(function + ": the volume " + volume + " is not a number from 0 (1: as "
                    + "loud as its node)");
        float pitch = (float) call.number(options + 1, 1);
        if (!(pitch > 0) || Float.isInfinite(pitch))
            throw new ScriptException(function + ": the pitch " + pitch + " is not a number above 0 (1: as recorded)");
        String node = call.has(options + 2) ? call.service().symbolName(call.symbol(options + 2)) : null;
        if (node != null && !SoundNodes.Has(service, node))
            throw new ScriptException(function + ": unknown gain node " + node + " (a node of the gain tree of the "
                    + "project)");
        // Of sound.play only: the placed ones have no such argument
        float pan = (float) (placed ? 0 : call.number(options + 3, 0));
        if (!(pan >= -1 && pan <= 1))
            throw new ScriptException(function + ": the pan " + pan + " is not a number from -1 (left) to 1 (right)");
        if (!Float.isFinite((float) x) || !Float.isFinite((float) y))
            throw new ScriptException(function + ": a finite position expected, got " + x + ", " + y);
        // A file that failed plays the fallback
        if (!sound.isLoaded() && !sound.hasFailed())
            throw new ScriptException(function + ": the sound " + name + " is not loaded: write its name in the text "
                    + "of the script (" + function + "(\"" + name + "\")) or load it in a batch");
        if (placed)
            service.playOnce(sound, node, volume, pitch, (float) x, (float) y);
        else if (call.has(options + 3))
            service.playOnce(sound, node, volume, pitch, pan);
        else
            service.playOnce(sound, node, volume, pitch);
    }

    private void listen(IHostCall call) {
        ISoundService service = sounds.service();
        if (service == null)
            throw new ScriptException("sound.listen: no sound here");
        ISoundListener listener = service.getListener();
        Entity entity = ScriptComponent.entity(call, 0);
        if (entity == null) {
            listener.followCamera();
            return;
        }
        ITarget2D target = listener.target();
        // Asked again at each update by a script: nothing made
        if (!(target instanceof MiddleOf) || ((MiddleOf) target).entity != entity)
            listener.follow(new MiddleOf(entity));
    }

    private void registerMusic(ScriptingSection scripting) {
        scripting.module("music")
                .function("play", ScriptSignature.of("Asks for a music (.music), or for an audio file as a music: it "
                                + "replaces the current one in a fade, at once when nothing plays, and goes on from a "
                                + "scene to the next; the one that plays already goes on. Without mix, its first one. "
                                + "A music (.music) whose name is written in the call is loaded with the script, an "
                                + "audio file at the call")
                                .argument("name", EScriptType.SYMBOL).optional("fade", EScriptType.NUMBER)
                                .optional("mix", EScriptType.SYMBOL), this::playMusic)
                .function("mix", ScriptSignature.of("Brings each layer of the current music to its volume in this mix, "
                                + "in a number of seconds (by default, the one of the music)")
                                .argument("name", EScriptType.SYMBOL).optional("fade", EScriptType.NUMBER),
                        this::mixMusic)
                .function("stop", ScriptSignature.of("Stops the music in a number of seconds (by default, the one of "
                                + "the music)").optional("fade", EScriptType.NUMBER), this::stopMusic)
                .function("position", ScriptSignature.of("Where the current music is, in seconds of its files; 0 before "
                                + "it starts").returns("seconds", EScriptType.NUMBER),
                        call -> call.result(music("music.position").position()))
                .function("beat", ScriptSignature.of("The beat of the current music, 0 on the first one (12.25: a "
                                + "quarter after the thirteenth); nil without music, or for one that does not give its "
                                + "beats per minute").returnsOptional("beat", EScriptType.NUMBER), call -> {
                            double beat = music("music.beat").beat();
                            if (Double.isNaN(beat))
                                call.resultNone();
                            else
                                call.result(beat);
                        });
    }

    private IMusicService music(String function) {
        IMusicService service = musics.service();
        if (service == null)
            throw new ScriptException(function + ": no music here");
        return service;
    }

    // Only when it is given
    private static float fade(IHostCall call, int index, String function) {
        float seconds = (float) call.number(index);
        if (!(seconds >= 0) || Float.isInfinite(seconds))
            throw new ScriptException(function + ": the fade " + seconds + " is not a number of seconds from 0");
        return seconds;
    }

    private void playMusic(IHostCall call) {
        IMusicService service = music("music.play");
        String name = call.service().symbolName(call.symbol(0));
        if (!musics.exists(name))
            throw new ScriptException("music.play: the music " + name + " is unknown");
        String mix = call.has(2) ? call.service().symbolName(call.symbol(2)) : null;
        if (mix != null)
            checkMix("music.play", name, mix);
        if (call.has(1))
            service.play(name, mix, fade(call, 1, "music.play"));
        else
            service.play(name, mix);
    }

    // Once its files are loaded; before, the music says it in the log when it starts
    private void checkMix(String function, String name, String mix) {
        Music music = name == null ? null : musics.music(name);
        if (music != null && !music.hasMix(mix))
            throw new ScriptException(function + ": the music " + name + " has no mix " + mix + " (known: "
                    + String.join(", ", music.mixes()) + ")");
    }

    private void mixMusic(IHostCall call) {
        IMusicService service = music("music.mix");
        String mix = call.service().symbolName(call.symbol(0));
        checkMix("music.mix", service.current(), mix);
        if (call.has(1))
            service.mix(mix, fade(call, 1, "music.mix"));
        else
            service.mix(mix);
    }

    private void stopMusic(IHostCall call) {
        IMusicService service = music("music.stop");
        if (call.has(0))
            service.stop(fade(call, 0, "music.stop"));
        else
            service.stop();
    }

    // The middle of an entity, its last one in a world
    private static final class MiddleOf implements ITarget2D {
        private final Entity entity;

        MiddleOf(Entity entity) {
            this.entity = entity;
        }

        @Override
        public void position(Vector2f out) {
            if (entity.world() != null)
                out.set(entity.x() + entity.width() * 0.5f, entity.y() + entity.height() * 0.5f);
        }
    }


    // The same arguments, another description
    private static ScriptSignature Described(ScriptSignature arguments, String description) {
        ScriptSignature described = ScriptSignature.of(description);
        for (ScriptSignature.Parameter parameter : arguments.arguments())
            described = parameter.optional() ? described.optional(parameter.name(), parameter.type())
                    : described.argument(parameter.name(), parameter.type());
        return described;
    }

    // Log

    private static void log(IHostCall call, ELogLevel level) {
        if (!Logger.isEnabled(level, Logger.CATEGORY_SCRIPTS))
            return;
        Entity caller = ScriptComponent.callingEntity(call);
        String line = call.where() + (caller == null ? "" : caller + ": ") + call.string(0);
        switch (level) {
            case DEBUG:
                Logger.Debug(Logger.CATEGORY_SCRIPTS, line);
                break;
            case WARNING:
                Logger.Warn(Logger.CATEGORY_SCRIPTS, line);
                break;
            case ERROR:
                Logger.Error(Logger.CATEGORY_SCRIPTS, line);
                break;
            default:
                Logger.Info(Logger.CATEGORY_SCRIPTS, line);
                break;
        }
    }

    // Input

    private IInputManager inputs() {
        IInputManager manager = inputs.get();
        if (manager == null)
            throw new ScriptException("input: no view here (the scripts of a scene read its inputs)");
        return manager;
    }

    // Those of the player given as second argument, those without player else
    private IInputs readings(IHostCall call) { return readings(call, 1); }

    // The player is the argument of this index
    private IInputs readings(IHostCall call, int argument) {
        IInputManager manager = inputs();
        if (!call.has(argument))
            return manager;
        int player = call.intValue(argument);
        if (player < 0)
            throw new ScriptException("input: a player is numbered from 0, not " + player);
        return manager.player(player);
    }

    private static IInputManager ViewInputs() {
        IView view = Views.currentOrNull();
        return view == null ? null : view.inputs();
    }

    // The action of the identifier, known by the inputs of the project: refused at the line of the script else
    private InputAction action(IHostCall call) {
        int symbol = call.symbol(0);
        if (symbol >= 0 && symbol < actions.length && actions[symbol] != null)
            return actions[symbol];
        String name = call.service().symbolName(symbol);
        InputAction made;
        try {
            made = InputAction.of(name);
        } catch (IllegalArgumentException e) {
            throw new ScriptException("input: the action ->" + name + "<- is not an identifier (\"game:jump\")");
        }
        InputRegistry declared = inputs().registry();
        if (declared != null && !declared.isDeclared(made))
            throw new ScriptException("input: unknown action " + name + " (an action of the project, its full "
                    + "identifier)");
        if (symbol >= 0) {
            if (symbol >= actions.length)
                actions = Arrays.copyOf(actions, Math.max(symbol + 1, actions.length * 2));
            actions[symbol] = made;
        }
        return made;
    }

    // Entities

    private static EntityWorld world(IHostCall call) {
        Entity caller = ScriptComponent.callingEntity(call);
        EntityWorld world = caller == null ? null : caller.world();
        if (world == null)
            throw new ScriptException("no entity world here: the module entities is called from a script of an "
                    + "entity, in its world");
        return world;
    }

    private void byScript(IHostCall call) {
        EntityWorld world = world(call);
        String script = call.service().symbolName(call.symbol(0));
        List<Entity> entities = world.entities();
        found.clear();
        try {
            for (int index = 0; index < entities.size(); ++index) {
                ScriptComponent component = entities.get(index).component(ScriptComponent.class);
                if (component != null && component.script().equals(script))
                    found.add(entities.get(index));
            }
            ScriptComponent.results(call, found);
        } finally {
            found.clear();
        }
    }

    private void findIn(IHostCall call) {
        EntityWorld world = world(call);
        found.clear();
        try {
            world.findIn((float) call.number(0), (float) call.number(1), (float) call.number(2),
                    (float) call.number(3), found);
            ScriptComponent.results(call, found);
        } finally {
            found.clear();
        }
    }
}
