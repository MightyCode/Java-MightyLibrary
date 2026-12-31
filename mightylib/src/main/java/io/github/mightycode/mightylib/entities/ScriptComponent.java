package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.combat.Hit;
import io.github.mightycode.mightylib.entities.internal.EntitiesAccess;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.MapPropertyList;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.scheduling.internal.SavedWaits;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptTable;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.Durations;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Drives its entity with a Lua script ({@code scripts/<name>.lua}): the table the file returns is the type of the
 * entities of the script, each entity has its own table ({@code self}) whose fields are free and whose methods are
 * those of the engine ({@code self:x()}, {@code self:send(...)}...). The callbacks the script defines are called:
 * {@code init(self)} once every entity of the map is in the world, {@code update(self, dt)} (seconds),
 * {@code draw(self)}, {@code onSignal(self, name, value, sender)}, {@code onAnimationEvent(self, name, frame)} and
 * {@code onAnimationEnd(self, clip)} (an {@link AnimationComponent} of the entity),
 * {@code onHit(self, attacker, damage, attack, dx, dy)} and {@code onHitLanded(self, target, damage, attack, dx, dy)}
 * (a hitbox and a hurtbox of the combat of the world), {@code onRemoved(self)}.
 * <p>
 * {@code self.props} holds the properties of the map object, read-only (a property of type object is the entity it
 * links, read at each access); {@code self.saved} reads and writes the persistent state of the entity at once.
 * <p>
 * A map object whose property {@link #PROPERTY} names a script gets this component: an entity of its own when its
 * class has no factory, else added after its factory (unless the factory added one). A script that is absent, fails,
 * or names a function after a method of the engine leaves the entity in the world with its script disabled
 * ({@link #failure()}). Main thread.
 */
public final class ScriptComponent extends EntityComponent implements EntityScripts.ISignalGuard {
    /** The property of a map object that names its script ({@code mechanisms/lever}). */
    public static final String PROPERTY = "LuaScript";

    private final String script;
    private final MapProperties properties;

    private EntityScripts scripts;
    private LuaScriptService service;
    private EntityScripts.ScriptType type;
    // The table of the entity, null outside of a world or when disabled at its addition
    private IScriptRef self;
    private boolean counted;
    private boolean disabled;
    private String failure;
    private boolean initializing;
    // The components of the declaration of the script, made at each entry and removed when the entity leaves (they
    // own what they draw with: a renderer unloaded at the exit is never drawn again)
    private boolean declared;
    private final List<EntityComponent> declaredComponents = new ArrayList<>(2);
    // What a reload keeps of the components declared it removed, until a version makes its own: a version refused
    // meanwhile makes none. The velocity of a body
    private boolean bodyReplaced;
    private float replacedVelocityX;
    private float replacedVelocityY;
    // Whether a sound played
    private boolean soundReplaced;
    private boolean replacedSoundPlayed;
    // Null: its position is not kept
    private String replacedSoundName;
    private float replacedSoundSeconds;
    // The entities told in by a zone, null without one
    private List<Entity> replacedZoneEntities;
    // The entity and its script, for the messages; with "(disabled)" before the message of a callback that fails
    private String context;
    private String failureContext;
    // How loud the last refusal of resolve is
    private int resolveLog;

    // The time of the world seen by the updates (seconds) and their count; the waits (after, every) by the name of their
    // function, in their order: when due, the update count when armed (due at a later update only)
    private double clock;
    private long ticks;
    private String[] waitNames = new String[0];
    private double[] waitDeadlines = new double[0];
    // Of those of every, in seconds; 0 for one of after
    private double[] waitPeriods = new double[0];
    private long[] waitArmed = new long[0];
    // What the store of the states keeps of those to save, null for the others
    private SavedWait[] waitSaved = new SavedWait[0];
    private int waitCount;

    // The calls of the game, which make the entity the calling one while they run (made at the first one)
    private GameCall gameCall;
    private final Map<String, GameFunction> gameFunctions = new HashMap<>();
    // The version of the script (ScriptType.generation) the entity ran last
    private int generation;
    // onAwake reached in the world, and init ended without error (or not defined): a reload runs init again
    // for an entity whose init did not end
    private boolean awoken;
    private boolean initDone;

    // The modules and the methods of the engine create the entities of the scripts through EntitiesAccess
    static {
        EntitiesAccess.setScriptSpawns(new ScriptSpawns());
        EntitiesAccess.setScriptReloads(entity -> {
            ScriptComponent script = entity.component(ScriptComponent.class);
            if (script != null && script.type != null)
                script.scripts.restart(script.type.data);
        });
    }

    private static final int LOG_NONE = 0;
    // Below, a period added to the time of a long game would be rounded to nothing (as Scheduler.every)
    private static final double MIN_PERIOD = SavedWaits.MIN_PERIOD;
    private static final int LOG_WARN = 1;
    private static final int LOG_ERROR = 2;

    /** The component of the script of this name, without properties ({@code self.props} empty). */
    public ScriptComponent(String script) {
        this(script, MapProperties.EMPTY);
    }

    /**
     * @param script     the name of the script ({@code mechanisms/lever} for {@code scripts/mechanisms/lever.lua})
     * @param properties what {@code self.props} holds, those of its map object
     */
    public ScriptComponent(String script, MapProperties properties) {
        Objects.requireNonNull(script, "script");
        if (script.isEmpty())
            throw new IllegalArgumentException("A script component names its script");
        this.script = script;
        this.properties = Objects.requireNonNull(properties, "properties");
    }

    /** The text of the property {@link #PROPERTY} of these properties, empty when they name no script. */
    public static String ScriptOf(MapProperties properties) {
        return properties.getString(PROPERTY, "");
    }

    /** The name of the script. */
    public String script() {
        return script;
    }

    /** True when no callback of the script is called any more ({@link #failure()} says why). */
    public boolean isDisabled() {
        return disabled;
    }

    /** Why the script is disabled (its file and line for an error of the script), {@code null} when it is not. */
    public String failure() {
        return failure;
    }

    /**
     * The table of the entity ({@code self}) for a call of the game, owned by the component: {@code null} outside of
     * a world, or when the script is disabled.
     */
    public IScriptRef self() {
        return disabled ? null : self;
    }

    /**
     * A function the script defines, owned by its script (never released by the caller): a callback of the game
     * ({@code onInteract}), called with {@code self} first ({@link #call}). {@code null} when the script does not
     * define it or is disabled.
     */
    public IScriptFunction function(String name) {
        Objects.requireNonNull(name, "name");
        newestVersion();
        if (disabled || self == null)
            return null;
        if (type.function(name) == null)
            return null;
        GameFunction made = gameFunctions.get(name);
        if (made == null) {
            made = new GameFunction(name);
            gameFunctions.put(name, made);
        }
        return made;
    }

    /**
     * Begins the call of a callback declared in the registry ({@code registry.scripting().callback}), {@code self}
     * given as its first argument: the game adds the arguments of its signature, then invokes it
     * ({@code script.call("onInteract").arg(player).invoke()}). An error of the script is logged without disabling
     * it. {@code null} when the script does not define it (no call of the script language) or is disabled.
     *
     * @throws IllegalArgumentException for a name that is not a declared callback: another function of the script is
     *                                  called by {@link #function}
     */
    public IScriptCall call(String name) {
        Objects.requireNonNull(name, "name");
        if (scripts == null)
            return null;
        int callback = scripts.callbackIndex(name);
        if (callback < 0)
            throw new IllegalArgumentException(name + " is not a declared callback (registry.scripting().callback); "
                    + "declared: " + scripts.callbackNames() + ". Another function of the script is called by "
                    + "function(name)");
        newestVersion();
        if (disabled || self == null || !type.defines(callback))
            return null;
        IScriptFunction function = function(name);
        return function == null ? null : function.call().arg(self);
    }

    /**
     * The table the scripts see for another entity (its own for an entity of a script, a bare one else), to give it
     * to a call of this script ({@code call("onInteract").arg(who)}); a new handle, released by the caller.
     * {@code null} when this script does not run or the entity is in no world.
     */
    public IScriptRef tableOf(Entity entity) {
        Objects.requireNonNull(entity, "entity");
        if (scripts == null || entity.world() == null)
            return null;
        return scripts.table(entity);
    }

    // The values ENTITY and ENTITIES of the functions of Java the scripts call (registry.scripting())

    /**
     * The entity of an argument {@link EScriptType#ENTITY} of a call of a script, {@code null} when the script left
     * it out (an optional argument).
     *
     * @throws ScriptException when the entity left its world during the call: an error of the script
     */
    public static Entity entity(IHostCall call, int index) {
        long handle = call.handle(index);
        if (handle == 0)
            return null;
        EntityScripts scripts = EntityScripts.Of(call);
        Entity entity = scripts == null ? null : scripts.entity(handle);
        if (entity == null)
            throw new ScriptException("argument " + (index + 1) + ": entity removed");
        return entity;
    }

    /**
     * The entity of this index (from 0) of a table a script gave to an argument {@link EScriptType#TABLE}
     * ({@link IHostCall#table}).
     *
     * @throws ScriptException when the entity left its world during the call: an error of the script
     */
    public static Entity entity(IHostCall call, ScriptTable table, int index) {
        EntityScripts scripts = EntityScripts.Of(call);
        Entity entity = scripts == null ? null : scripts.entity(table.entityHandle(index));
        if (entity == null)
            throw new ScriptException("field '" + table.entityName(index) + "': entity removed");
        return entity;
    }

    /**
     * Gives the next result {@link EScriptType#ENTITY} of a call of a script: the script receives the table of the
     * entity; {@code null}, or an entity in no world, gives {@code nil} (an optional result only).
     *
     * @throws IllegalStateException when the service runs no script of entity
     */
    public static void result(IHostCall call, Entity entity) {
        call.resultHandle(entity == null ? 0 : scriptsOf(call).handle(entity));
    }

    /**
     * Gives the next result {@link EScriptType#ENTITIES} of a call of a script: the tables of these entities, in
     * their order, those in no world left out. Allocates nothing in Java.
     *
     * @throws IllegalStateException when the service runs no script of entity
     */
    public static void results(IHostCall call, List<? extends Entity> entities) {
        call.resultHandles();
        if (entities.isEmpty())
            return;
        EntityScripts scripts = scriptsOf(call);
        for (int index = 0; index < entities.size(); ++index) {
            long handle = scripts.handle(entities.get(index));
            if (handle != 0)
                call.addHandle(handle);
        }
    }

    /**
     * The entity whose script calls, during a call of a function of Java by a script: the one of the callback that
     * runs, or of the call of the game ({@link #call}, {@link #function}); the innermost when a callback runs
     * another one through Java. {@code null} outside of a call of an entity (a script without entity).
     */
    public static Entity callingEntity(IHostCall call) {
        EntityScripts scripts = EntityScripts.Of(call);
        return scripts == null ? null : scripts.caller();
    }

    private static EntityScripts scriptsOf(IHostCall call) {
        EntityScripts scripts = EntityScripts.Of(call);
        if (scripts == null)
            throw new IllegalStateException("The script service of this call runs no script of entity");
        return scripts;
    }

    @Override
    public boolean refusesSignals() {
        return initializing;
    }

    // Hooks

    /**
     * Before its entity enters its world (an entity a script creates, added during a pass): the table of the entity
     * made now, so that the script that creates it writes its fields before its init. Its methods that need the world
     * are refused until it enters ({@link EntityScripts}); removed before it enters, the table dies.
     *
     * @return null, or why the script cannot run (nothing made, nothing logged)
     */
    String reserve() {
        Entity entity = entity();
        if (entity == null || entity.world() == null || entity.place() != Entity.PENDING_ADD || self != null)
            throw new IllegalStateException("The table of an entity is made between its addition and its entry, "
                    + "once");
        context = entity + ", script " + script;
        failureContext = context + " (disabled)";
        String refused = resolve(entity);
        if (refused != null) {
            forget();
            return refused;
        }
        return null;
    }

    // The entity left before it entered its world: its table made by reserve dies with it (EntityScripts.release)
    void forget() {
        if (self != null) {
            self.release();
            self = null;
        }
        if (counted) {
            --type.entities;
            counted = false;
        }
    }

    // The scripts, the script, its type and the table of the entity: null, or why the script cannot run
    // (resolveLog: how loud)
    private String resolve(Entity entity) {
        EntityWorld world = entity.world();
        ScriptSource source = world.scriptSource() != null ? world.scriptSource() : ScriptSource.OfEngine();
        scripts = source.scripts();
        resolveLog = LOG_WARN;
        if (scripts == null)
            return source.unavailable();
        service = scripts.service();
        ScriptData data = source.data(script);
        if (data == null)
            return "no script " + ScriptData.PathOf(script);
        if (data.hasFailed())
            return data.path() + ": the script failed to load (see the warning of the resources)";
        if (!data.isLoaded())
            return data.path() + ": the script is not loaded (a script of a map object is loaded with its map; "
                    + "load the others before)";

        type = scripts.typeOf(data);
        generation = type.generation;
        gameFunctions.clear();
        ++type.entities;
        counted = true;
        resolveLog = LOG_ERROR;
        if (type.failure != null)
            return type.failure;

        String refused = makeTable(entity);
        resolveLog = LOG_NONE;
        return refused;
    }

    // The table of the entity, its props filled: null, or why it could not be made
    private String makeTable(Entity entity) {
        IScriptRef values = scripts.props();
        try {
            Fill(scripts, values, properties, true, "self.props");
            self = scripts.instance(type.meta, entity, values, entity.id() != null);
        } finally {
            values.release();
        }
        return self == null ? FirstLine(service.lastError()) : null;
    }

    @Override
    protected void onAdded(Entity entity) {
        disabled = false;
        failure = null;
        awoken = false;
        initDone = false;
        bodyReplaced = false;
        soundReplaced = false;
        replacedZoneEntities = null;
        // Entity "lever" map#3 (the type of the entity first)
        context = entity + ", script " + script;
        failureContext = context + " (disabled)";

        // Made before by reserve: the fields the creator wrote are kept
        if (self == null) {
            String refused = resolve(entity);
            if (refused != null) {
                disable(refused, resolveLog);
                return;
            }
        }
        // The components the script declares, made at each entry
        if (type.declares && !declared)
            declareComponents(entity);
    }

    // The components the script declares made and added to the entity; false when the declaration failed (disabled)
    private boolean declareComponents(Entity entity) {
        service.setErrorContext(failureContext);
        scripts.enter(entity);
        try {
            declared = scripts.declare(type, self, entity, declaredComponents);
            if (!declared)
                failed();
            return declared;
        } finally {
            scripts.leave();
            service.setErrorContext(null);
        }
    }

    @Override
    protected void onAwake() {
        current(true);
        awoken = true;
        takeSavedWaits();
        runInit();
    }

    // init, when the script defines it and runs: initDone once it ends without error
    private void runInit() {
        if (disabled)
            return;
        if (type.init == null) {
            initDone = true;
            return;
        }
        initializing = true;
        service.setErrorContext(failureContext);
        scripts.enter(entity());
        try {
            if (type.init.call().arg(self).invoke())
                initDone = true;
            else
                failed();
        } finally {
            scripts.leave();
            service.setErrorContext(null);
            initializing = false;
        }
    }

    @Override
    protected void update(float seconds) {
        current(true);
        if (disabled)
            return;
        ++ticks;
        clock += seconds;
        if (waitCount > 0) {
            keepTimeLeft();
            runWaits();
        }
        if (disabled || type.update == null)
            return;
        service.setErrorContext(failureContext);
        scripts.enter(entity());
        try {
            if (!type.update.call().arg(self).arg(seconds).invoke())
                failed();
        } finally {
            scripts.leave();
            service.setErrorContext(null);
        }
    }

    @Override
    protected void draw() {
        newestVersion();
        if (disabled || type.draw == null)
            return;
        service.setErrorContext(failureContext);
        scripts.enter(entity());
        try {
            if (!type.draw.call().arg(self).invoke())
                failed();
        } finally {
            scripts.leave();
            service.setErrorContext(null);
        }
    }

    @Override
    protected void onSignal(String signal, Object value, Entity sender) {
        newestVersion();
        if (disabled || type.onSignal == null)
            return;
        if (!EntityScripts.IsScriptValue(value) && type.unreadableSignals.add(signal))
            Logger.Warn(Logger.CATEGORY_SCRIPTS, context + ": the value of the signal " + signal + " ("
                    + value.getClass().getSimpleName() + ") is not one a script receives (nil, boolean, number, "
                    + "string, entity): nil given");
        service.setErrorContext(failureContext);
        scripts.enter(entity());
        try {
            if (!scripts.signal(type.onSignal, self, service.symbol(signal), value, sender))
                failed();
        } finally {
            scripts.leave();
            service.setErrorContext(null);
        }
    }

    @Override
    protected void onAnimationEvent(String event, int frame, AnimationComponent component) {
        newestVersion();
        if (disabled || type.onAnimationEvent == null)
            return;
        service.setErrorContext(failureContext);
        scripts.enter(entity());
        try {
            if (!type.onAnimationEvent.call().arg(self).argSymbol(service.symbol(event)).arg(frame).invoke())
                failed();
        } finally {
            scripts.leave();
            service.setErrorContext(null);
        }
    }

    @Override
    protected void onAnimationEnd(AnimationComponent component) {
        newestVersion();
        if (disabled || type.onAnimationEnd == null)
            return;
        String clip = component.animator().getCurrentName();
        if (clip == null)
            return;
        service.setErrorContext(failureContext);
        scripts.enter(entity());
        try {
            if (!type.onAnimationEnd.call().arg(self).argSymbol(service.symbol(clip)).invoke())
                failed();
        } finally {
            scripts.leave();
            service.setErrorContext(null);
        }
    }

    @Override
    protected void onHit(Hit hit) {
        newestVersion();
        if (!disabled && type.onHit != null)
            callHit(type.onHit, hit.attacker(), hit);
    }

    @Override
    protected void onHitLanded(Hit hit) {
        newestVersion();
        if (!disabled && type.onHitLanded != null)
            callHit(type.onHitLanded, hit.target(), hit);
    }

    // onHit(self, attacker, damage, attack, dx, dy) or onHitLanded(self, target, ...)
    private void callHit(IScriptFunction callback, Entity other, Hit hit) {
        service.setErrorContext(failureContext);
        scripts.enter(entity());
        try {
            if (!scripts.hit(callback, self, other, hit.damage(), service.symbol(hit.attack()), hit.directionX(),
                    hit.directionY()))
                failed();
        } finally {
            scripts.leave();
            service.setErrorContext(null);
        }
    }

    // Waits

    /**
     * Calls the function of this name of the script (with {@code self}, no other argument) once this time has passed
     * in the world of the entity (the sum of its updates, at least one update), before its update: what
     * {@code self:after(seconds, "method")} does. One wait per function: a new one replaces the old. Lost when the
     * entity leaves its world. Nothing when the script does not run.
     *
     * @throws IllegalArgumentException for seconds that are not 0 or more, or a function the script does not define
     */
    public void after(double seconds, String method) {
        after(seconds, method, false);
    }

    /**
     * As {@link #after(double, String)}; saved, the wait is kept with the state of the entity
     * ({@link EntityWorld#states()}): it stops when the entity leaves its world and goes on, with the time it had left,
     * when its map makes it again, in this game or one loaded from its save. It waits again before {@code init} runs,
     * where the script reads it ({@link #waitLeft}) before asking for a new one. What
     * {@code self:after(seconds, "method", true)} does.
     *
     * @throws IllegalStateException for a wait to save of an entity without identifier (made by the code) or in no
     *                               world
     */
    public void after(double seconds, String method, boolean saved) {
        Objects.requireNonNull(method, "method");
        if (!(seconds >= 0) || Double.isInfinite(seconds))
            throw new IllegalArgumentException("0 seconds or more, got " + seconds);
        wait(seconds, 0, method, saved);
    }

    /**
     * Calls the function of this name each time this period has passed in the world of the entity, until
     * {@link #cancel}: what {@code self:every(seconds, "method")} does. The rhythm is exact: an update longer than the
     * period calls it once per period passed. Otherwise as {@link #after}, which it replaces for the same function.
     *
     * @throws IllegalArgumentException for a period under a microsecond, or a function the script does not define
     */
    public void every(double seconds, String method) {
        every(seconds, method, false);
    }

    /**
     * As {@link #every(double, String)}; saved, it goes on from where it was in its period, as
     * {@link #after(double, String, boolean)}.
     *
     * @throws IllegalStateException as {@link #after(double, String, boolean)}
     */
    public void every(double seconds, String method, boolean saved) {
        Objects.requireNonNull(method, "method");
        if (!(seconds >= MIN_PERIOD) || Double.isInfinite(seconds))
            throw new IllegalArgumentException("a period of a microsecond or more, got " + seconds + " seconds");
        wait(seconds, seconds, method, saved);
    }

    /**
     * The seconds left, in the time of the entity, before the function of this name is called ({@link #after},
     * {@link #every}); -1 when it does not wait.
     */
    public double waitLeft(String method) {
        int index = waitIndex(Objects.requireNonNull(method, "method"));
        return index < 0 ? -1 : Math.max(0, waitDeadlines[index] - clock);
    }

    private void wait(double seconds, double period, String method, boolean saved) {
        newestVersion();
        if (disabled || self == null)
            return;
        if (type.function(method) == null)
            throw new IllegalArgumentException("the script defines no function '" + method + "'");
        // Asked while it leaves for good: never made again
        SavedWait kept = saved && !entity().isRemovedForGood()
                ? new SavedWait(entity().savedWaits(), method, seconds, period) : null;
        arm(seconds, period, method, kept);
    }

    // Those its last visit or the game loaded left, but a function its creator already made wait
    private void takeSavedWaits() {
        if (disabled || self == null || !entity().hasSavedWaits())
            return;
        for (Map.Entry<String, SavedWait> entry : List.copyOf(entity().savedWaits().entrySet())) {
            SavedWait saved = entry.getValue();
            int armed = waitIndex(entry.getKey());
            if (armed >= 0) {
                // Replaced by one that is not saved
                if (waitSaved[armed] != saved)
                    saved.remove();
                continue;
            }
            if (type.function(entry.getKey()) == null) {
                Logger.Warn(Logger.CATEGORY_ENTITIES, context + ": the wait saved for the function '" + entry.getKey()
                        + "', which the script no longer defines, is forgotten");
                saved.remove();
                continue;
            }
            arm(saved.left, saved.period, entry.getKey(), saved);
        }
    }

    // Replaces the one of the same function
    private void arm(double seconds, double period, String method, SavedWait saved) {
        int index = waitIndex(method);
        if (index < 0) {
            if (waitCount == waitNames.length) {
                int size = Math.max(4, waitCount * 2);
                waitNames = Arrays.copyOf(waitNames, size);
                waitDeadlines = Arrays.copyOf(waitDeadlines, size);
                waitPeriods = Arrays.copyOf(waitPeriods, size);
                waitArmed = Arrays.copyOf(waitArmed, size);
                waitSaved = Arrays.copyOf(waitSaved, size);
            }
            index = waitCount++;
            waitNames[index] = method;
        } else if (waitSaved[index] != null) {
            waitSaved[index].remove();
        }
        waitSaved[index] = saved;
        waitDeadlines[index] = clock + seconds;
        waitPeriods[index] = period;
        waitArmed[index] = ticks;
    }

    /**
     * Stops the wait of the function of this name ({@link #after}, {@link #every}).
     *
     * @return false when it was not waiting
     */
    public boolean cancel(String method) {
        Objects.requireNonNull(method, "method");
        int index = waitIndex(method);
        if (index < 0)
            return false;
        removeWait(index);
        return true;
    }

    // The interned names of the scripts compare by identity first
    private int waitIndex(String method) {
        for (int index = 0; index < waitCount; ++index) {
            String name = waitNames[index];
            if (name == method || name.equals(method))
                return index;
        }
        return -1;
    }

    private void removeWait(int index) {
        if (waitSaved[index] != null)
            waitSaved[index].remove();
        --waitCount;
        System.arraycopy(waitSaved, index + 1, waitSaved, index, waitCount - index);
        waitSaved[waitCount] = null;
        System.arraycopy(waitNames, index + 1, waitNames, index, waitCount - index);
        System.arraycopy(waitDeadlines, index + 1, waitDeadlines, index, waitCount - index);
        System.arraycopy(waitPeriods, index + 1, waitPeriods, index, waitCount - index);
        System.arraycopy(waitArmed, index + 1, waitArmed, index, waitCount - index);
        waitNames[waitCount] = null;
    }

    // The waits due, in their order: each one leaves the table before its function runs, or goes on to its next period
    // (the function may wait again, for the next update at the soonest, or cancel others: the table is looked at again
    // from its start)
    private void runWaits() {
        int index = 0;
        while (index < waitCount && !disabled) {
            if (waitArmed[index] >= ticks || !Durations.IsOver(waitDeadlines[index] - clock)) {
                ++index;
                continue;
            }
            String method = waitNames[index];
            IScriptFunction function = type.function(method);
            // A period goes on, unless a new version of the script has no such function any more
            if (waitPeriods[index] > 0 && function != null) {
                waitDeadlines[index] += waitPeriods[index];
                // The function may save the game
                keepTimeLeft();
            } else {
                removeWait(index);
            }
            if (function == null)
                continue;
            service.setErrorContext(failureContext);
            scripts.enter(entity());
            try {
                if (!function.call().arg(self).invoke())
                    failed();
            } finally {
                scripts.leave();
                service.setErrorContext(null);
            }
            index = 0;
        }
    }

    // For the store of the states, which the game may write at any time
    private void keepTimeLeft() {
        for (int i = 0; i < waitCount; ++i) {
            if (waitSaved[i] != null)
                waitSaved[i].left = waitDeadlines[i] - clock;
        }
    }

    // Those to save stay in their store
    private void clearWaits() {
        Arrays.fill(waitNames, 0, waitCount, null);
        Arrays.fill(waitSaved, 0, waitCount, null);
        waitCount = 0;
    }

    @Override
    protected void onRemoved() {
        // The entity leaves: no reload step, the callback of the new version
        current(false);
        awoken = false;
        initDone = false;
        if (!disabled && self != null && type.onRemoved != null) {
            service.setErrorContext(failureContext);
            scripts.enter(entity());
            try {
                if (!type.onRemoved.call().arg(self).invoke())
                    failed();
            } finally {
                scripts.leave();
                service.setErrorContext(null);
            }
        }
        // After the callback: a wait it asks is lost too
        clearWaits();
        Entity entity = entity();
        for (int i = 0; i < declaredComponents.size(); ++i)
            entity.remove(declaredComponents.get(i));
        declaredComponents.clear();
        declared = false;
        if (self != null) {
            self.release();
            self = null;
        }
        if (counted) {
            --type.entities;
            if (disabled)
                --type.disabled;
            counted = false;
        }
    }

    // A call of the game: the entity is the calling one while the function runs

    private final class GameCall implements IScriptCall {
        // Null when the script no longer defines the function: the call fails with this message
        private IScriptCall inner;
        private String missing;

        GameCall begin(IScriptCall call, String missing) {
            inner = call;
            this.missing = missing;
            return this;
        }

        @Override
        public IScriptCall arg(double value) {
            if (inner != null)
                inner.arg(value);
            return this;
        }

        @Override
        public IScriptCall arg(long value) {
            if (inner != null)
                inner.arg(value);
            return this;
        }

        @Override
        public IScriptCall arg(boolean value) {
            if (inner != null)
                inner.arg(value);
            return this;
        }

        @Override
        public IScriptCall arg(String value) {
            if (inner != null)
                inner.arg(value);
            return this;
        }

        @Override
        public IScriptCall argSymbol(int symbol) {
            if (inner != null)
                inner.argSymbol(symbol);
            return this;
        }

        @Override
        public IScriptCall arg(IScriptRef value) {
            if (inner != null)
                inner.arg(value);
            return this;
        }

        @Override
        public IScriptCall argNone() {
            if (inner != null)
                inner.argNone();
            return this;
        }

        @Override
        public boolean invoke() {
            return invoke(0);
        }

        @Override
        public boolean invoke(int results) {
            scripts.enter(entity());
            try {
                if (inner == null) {
                    Logger.Error(Logger.CATEGORY_SCRIPTS, missing);
                    return false;
                }
                return inner.invoke(results);
            } finally {
                scripts.leave();
            }
        }

        @Override
        public boolean isNone(int index) {
            return inner == null || inner.isNone(index);
        }

        @Override
        public double number(int index) {
            return inner == null ? 0 : inner.number(index);
        }

        @Override
        public long integer(int index) {
            return inner == null ? 0 : inner.integer(index);
        }

        @Override
        public boolean bool(int index) {
            return inner != null && inner.bool(index);
        }

        @Override
        public String string(int index) {
            return inner == null ? null : inner.string(index);
        }

        @Override
        public IScriptRef ref(int index) {
            return inner == null ? null : inner.ref(index);
        }
    }

    // Read by its name at each call: the function of the version of the script the entity runs
    private final class GameFunction implements IScriptFunction {
        private final String name;

        GameFunction(String name) {
            this.name = name;
        }

        // The function of the current version of the script, null when it no longer defines it (reloaded)
        private IScriptFunction inner() {
            newestVersion();
            return type.function(name);
        }

        private String missing() {
            return context + ": the script no longer defines the function '" + name + "' (reloaded)";
        }

        @Override
        public IScriptCall call() {
            if (gameCall == null)
                gameCall = new GameCall();
            IScriptFunction inner = inner();
            return inner == null ? gameCall.begin(null, missing()) : gameCall.begin(inner.call(), null);
        }

        @Override
        public boolean invoke() {
            IScriptFunction inner = inner();
            if (inner == null) {
                Logger.Error(Logger.CATEGORY_SCRIPTS, missing());
                return false;
            }
            scripts.enter(entity());
            try {
                return inner.invoke();
            } finally {
                scripts.leave();
            }
        }

        // Owned by the type of the script
        @Override
        public void release() {
            // Nothing to release: the type releases its functions
        }

        @Override
        public boolean isReleased() {
            IScriptFunction inner = inner();
            return inner == null || inner.isReleased();
        }

        @Override
        public IScriptFunction function(String name) {
            IScriptFunction inner = inner();
            return inner == null ? null : inner.function(name);
        }
    }

    // The type brought to the version of its script before the entity runs it (EntityScripts.current): once the
    // script is reloaded, the entity runs the new version with its table kept. Its reload step waits for its next
    // update (or awakening), out of the passes of the other callbacks
    private void newestVersion() {
        if (type != null)
            scripts.current(type);
    }

    // The same, then the reload step of the entity when its script took a new version since its last step (none
    // when step is false: the entity leaves)
    private void current(boolean step) {
        if (type == null)
            return;
        scripts.current(type);
        if (generation == type.generation)
            return;
        generation = type.generation;
        if (step)
            reloaded();
    }

    // The script of the entity was reloaded (a new version taken), on the main thread before the entity runs it: the
    // entity runs it from now on, even when it was disabled. Its table is kept, or made when it had none (refused at
    // its addition); the components it declares are made again when they changed (the velocity of a body kept);
    // then init when it had not ended (all of them for a restart), else onReload
    private void reloaded() {
        Entity entity = entity();
        if (entity == null || entity.world() == null || type.failure != null)
            return;
        boolean restart = type.restartGeneration == generation;
        if (disabled) {
            disabled = false;
            failure = null;
            if (counted)
                --type.disabled;
        }
        if (self == null) {
            String refused = makeTable(entity);
            if (refused != null) {
                disable(refused, LOG_ERROR);
                return;
            }
        }
        if (declared ? scripts.componentsChanged(type, self) : type.declares) {
            if (!redeclare(entity))
                return;
        } else {
            // Taken without components to make: what versions refused before it had kept is over
            bodyReplaced = false;
            soundReplaced = false;
            replacedZoneEntities = null;
        }
        // init comes with the awakening of the entity
        if (!awoken)
            return;
        if (restart || !initDone) {
            // Left in their store by a version that did not run
            if (!initDone)
                takeSavedWaits();
            runInit();
            return;
        }
        if (type.onReload == null)
            return;
        service.setErrorContext(failureContext);
        scripts.enter(entity);
        try {
            if (!type.onReload.call().arg(self).invoke())
                failed();
        } finally {
            scripts.leave();
            service.setErrorContext(null);
        }
    }

    // The components declared by the previous version removed, those of the new one made: false when they could not
    // be made (disabled). A body keeps its velocity; a sound that played plays the new one, from its position if it is
    // still the same sound (a described one draws another variant, from its start); one that did not stays silent,
    // whatever the new version says of its start; those in a zone do not enter the new one again. All are kept across
    // the versions refused
    private boolean redeclare(Entity entity) {
        for (int i = 0; i < declaredComponents.size(); ++i) {
            EntityComponent component = declaredComponents.get(i);
            if (component instanceof ArcadeBodyComponent) {
                ArcadeBody previousBody = ((ArcadeBodyComponent) component).body();
                bodyReplaced = true;
                replacedVelocityX = previousBody.velocityX();
                replacedVelocityY = previousBody.velocityY();
            }
            // Before the entity is awake, no sound started: the new one starts with it
            if (component instanceof SoundComponent && component.isAwoken()) {
                SoundComponent previousSound = (SoundComponent) component;
                soundReplaced = true;
                replacedSoundPlayed = previousSound.isPlaying();
                replacedSoundName = previousSound.playsVariant() ? null : previousSound.soundName();
                replacedSoundSeconds = previousSound.playedSeconds();
                previousSound.stop(0);
            }
            if (component instanceof ArcadeZoneComponent)
                replacedZoneEntities = new ArrayList<>(((ArcadeZoneComponent) component).entities());
            entity.remove(component);
        }
        declaredComponents.clear();
        declared = false;
        if (type.declares && !declareComponents(entity))
            return false;
        boolean bodyKnown = bodyReplaced;
        boolean soundKnown = soundReplaced;
        List<Entity> zoneEntities = replacedZoneEntities;
        bodyReplaced = false;
        soundReplaced = false;
        replacedZoneEntities = null;
        if (!type.declares)
            return true;
        if (bodyKnown) {
            for (int i = 0; i < declaredComponents.size(); ++i) {
                EntityComponent component = declaredComponents.get(i);
                if (component instanceof ArcadeBodyComponent)
                    ((ArcadeBodyComponent) component).body().setVelocity(replacedVelocityX, replacedVelocityY);
            }
        }
        if (zoneEntities != null) {
            for (int i = 0; i < declaredComponents.size(); ++i) {
                EntityComponent component = declaredComponents.get(i);
                if (component instanceof ArcadeZoneComponent)
                    ((ArcadeZoneComponent) component).resume(zoneEntities);
            }
        }
        if (soundKnown) {
            for (int i = 0; i < declaredComponents.size(); ++i) {
                EntityComponent component = declaredComponents.get(i);
                if (!(component instanceof SoundComponent))
                    continue;
                SoundComponent sound = (SoundComponent) component;
                if (!replacedSoundPlayed) {
                    sound.stop(0);
                    continue;
                }
                sound.play();
                if (sound.soundName().equals(replacedSoundName))
                    sound.seek(replacedSoundSeconds);
            }
        }
        return true;
    }

    // A callback failed: logged by the script service with the context, the script is disabled
    private void failed() {
        disable(FirstLine(service.lastError()), LOG_NONE);
    }

    private void disable(String message, int log) {
        disabled = true;
        failure = message;
        if (counted)
            ++type.disabled;
        if (log == LOG_ERROR)
            Logger.Error(Logger.CATEGORY_SCRIPTS, context + " disabled: " + message);
        else if (log == LOG_WARN)
            Logger.Warn(Logger.CATEGORY_SCRIPTS, context + " disabled: " + message);
    }

    private static String FirstLine(String message) {
        if (message == null)
            return "unknown error of the script";
        int end = message.indexOf('\n');
        return end < 0 ? message : message.substring(0, end).trim();
    }

    // The values of self.props: those of the object, named by path in the errors; a link, or a list of links (only
    // objects: EntityWorld.IsListOfObjects), only at the top (Entity.link, Entity.links)
    static void Fill(EntityScripts scripts, IScriptRef values, MapProperties properties, boolean top,
                     String path) {
        for (String name : properties.names()) {
            switch (properties.type(name)) {
                case BOOL:
                    scripts.prop(values, name, properties.getBool(name, false) ? EntityScripts.TRUE
                            : EntityScripts.FALSE, 0, 0, null);
                    break;
                case INT:
                    scripts.prop(values, name, EntityScripts.INTEGER, properties.getLong(name, 0), 0, null);
                    break;
                case FLOAT:
                    scripts.prop(values, name, EntityScripts.FLOAT, 0, properties.getDouble(name, 0), null);
                    break;
                case STRING:
                    scripts.prop(values, name, EntityScripts.TEXT, 0, 0, properties.getString(name, ""));
                    break;
                case COLOR:
                    // 0xAARRGGBB, positive
                    scripts.prop(values, name, EntityScripts.INTEGER,
                            properties.getColorArgb(name, 0) & 0xFFFFFFFFL, 0, null);
                    break;
                case FILE:
                    scripts.prop(values, name, EntityScripts.TEXT, 0, 0, properties.getFile(name, ""));
                    break;
                case OBJECT:
                    if (top)
                        scripts.prop(values, name, EntityScripts.LINK, 0, 0, null);
                    else
                        scripts.prop(values, name, EntityScripts.INTEGER, properties.getObject(name, 0), 0, null);
                    break;
                case CLASS: {
                    IScriptRef nested = scripts.nested(values, name, path + "." + name);
                    try {
                        Fill(scripts, nested, properties.getNested(name), false, path + "." + name);
                    } finally {
                        nested.release();
                    }
                    break;
                }
                case LIST: {
                    MapPropertyList list = properties.getList(name);
                    if (top && EntityWorld.IsListOfObjects(list)) {
                        scripts.prop(values, name, EntityScripts.LINKS, 0, 0, null);
                        break;
                    }
                    IScriptRef nested = scripts.nested(values, name, path + "." + name);
                    try {
                        FillList(scripts, nested, list, path + "." + name);
                    } finally {
                        nested.release();
                    }
                    break;
                }
                default:
                    break;
            }
        }
    }

    // The elements of a list of values of self.props, from 1 (an object: its id)
    private static void FillList(EntityScripts scripts, IScriptRef values, MapPropertyList list, String path) {
        for (int i = 0; i < list.size(); ++i) {
            int index = i + 1;
            switch (list.type(i)) {
                case BOOL:
                    scripts.element(values, index, list.getBool(i, false) ? EntityScripts.TRUE : EntityScripts.FALSE,
                            0, 0, null);
                    break;
                case INT:
                    scripts.element(values, index, EntityScripts.INTEGER, list.getLong(i, 0), 0, null);
                    break;
                case FLOAT:
                    scripts.element(values, index, EntityScripts.FLOAT, 0, list.getDouble(i, 0), null);
                    break;
                case STRING:
                    scripts.element(values, index, EntityScripts.TEXT, 0, 0, list.getString(i, ""));
                    break;
                case COLOR:
                    scripts.element(values, index, EntityScripts.INTEGER, list.getColorArgb(i, 0) & 0xFFFFFFFFL, 0,
                            null);
                    break;
                case FILE:
                    scripts.element(values, index, EntityScripts.TEXT, 0, 0, list.getFile(i, ""));
                    break;
                case OBJECT:
                    scripts.element(values, index, EntityScripts.INTEGER, list.getObject(i, 0), 0, null);
                    break;
                case CLASS: {
                    String what = path + "[" + index + "]";
                    IScriptRef nested = scripts.nested(values, index, what);
                    try {
                        Fill(scripts, nested, list.getNested(i), false, what);
                    } finally {
                        nested.release();
                    }
                    break;
                }
                case LIST: {
                    String what = path + "[" + index + "]";
                    IScriptRef nested = scripts.nested(values, index, what);
                    try {
                        FillList(scripts, nested, list.getList(i), what);
                    } finally {
                        nested.release();
                    }
                    break;
                }
                default:
                    break;
            }
        }
    }
}
