package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.IHostFunction;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.IScriptService;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.services.EngineServices;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The entities as the scripts of one engine see them: the glue (GLUE_PATH, a Lua file of the source of the engine)
 * run once in its Lua state, the handles of the entities met by the scripts, the functions of Java the methods of
 * the glue call. One per engine, made at the first script of an entity. Main thread of the engine.
 */
final class EntityScripts {
    static final String GLUE_PATH = "scripting/entity.lua";
    static final String GLUE_FILE = "mightylib/" + GLUE_PATH;

    // The kinds of the values that cross between Java and the glue (entity.lua)
    static final int NIL = 0;
    static final int FALSE = 1;
    static final int TRUE = 2;
    static final int INTEGER = 3;
    static final int FLOAT = 4;
    static final int TEXT = 5;
    static final int ENTITY = 6;
    static final int LINK = 7;

    private final LuaScriptService service;
    private final EntityHandles handles = new EntityHandles();
    private final IScriptRef glue;
    private final IScriptFunction typeFunction;
    private final IScriptFunction propsFunction;
    private final IScriptFunction propFunction;
    private final IScriptFunction nestedFunction;
    private final IScriptFunction instanceFunction;
    private final IScriptFunction entityFunction;
    private final IScriptFunction releaseFunction;
    private final IScriptFunction signalFunction;
    private final IScriptFunction countFunction;

    // The scripts of an engine, or why it has none
    private static final class Holder {
        EntityScripts scripts;
        String unavailable;
    }

    /**
     * The scripts of the entities of this engine, made at the first call; {@code null} when its script service runs
     * no Lua ({@link #unavailable(Engine)} says why).
     */
    static EntityScripts of(Engine engine) {
        return holder(engine).scripts;
    }

    /** Why the engine has no scripts of entities, {@code null} when it has them. */
    static String unavailable(Engine engine) {
        return holder(engine).unavailable;
    }

    private static Holder holder(Engine engine) {
        Objects.requireNonNull(engine, "engine");
        Holder holder = MainAccess.engine().attachment(engine, Holder.class, Holder::new);
        if (holder.scripts == null && holder.unavailable == null) {
            IScriptService service = engine.hasService(EngineServices.SCRIPTING)
                    ? engine.scripting() : null;
            if (!(service instanceof LuaScriptService) || !service.available()) {
                holder.unavailable = "no script runs (" + (service == null ? "no script service"
                        : "script service " + service.language()) + ")";
            } else {
                byte[] source = LuaScriptService.ReadEngineFile(engine.resources().sources(), GLUE_PATH,
                        "The glue of the entity scripts");
                holder.scripts = new EntityScripts((LuaScriptService) service, source);
            }
        }
        return holder;
    }

    /**
     * @throws ScriptException when the glue fails
     */
    EntityScripts(LuaScriptService service, byte[] glueSource) {
        this.service = Objects.requireNonNull(service, "service");
        // One per state: the glue fills the table of the handles the functions of the registry read
        if (service.attachment(EntityScripts.class) != null)
            throw new IllegalStateException("The script service already has the scripts of its entities");
        glue = service.loadGlue(GLUE_FILE, glueSource, hostFunctions());
        service.attach(EntityScripts.class, this);
        typeFunction = required("type");
        propsFunction = required("props");
        propFunction = required("prop");
        nestedFunction = required("nested");
        instanceFunction = required("instance");
        entityFunction = required("entity");
        releaseFunction = required("release");
        signalFunction = required("signal");
        countFunction = required("count");
    }

    private IScriptFunction required(String name) {
        IScriptFunction function = glue.function(name);
        if (function == null)
            throw new IllegalStateException("The glue " + GLUE_FILE + " returns no function " + name);
        return function;
    }

    LuaScriptService service() {
        return service;
    }

    /**
     * The scripts of the entities of the service of this call, made for the engine of the thread when it is the
     * engine of this service; {@code null} when no entity can be met there.
     */
    static EntityScripts Of(IHostCall call) {
        IScriptService service = call.service();
        if (!(service instanceof LuaScriptService))
            return null;
        EntityScripts scripts = ((LuaScriptService) service).attachment(EntityScripts.class);
        if (scripts != null)
            return scripts;
        Engine engine = Engine.currentOrNull();
        if (engine == null || !engine.hasService(EngineServices.SCRIPTING) || engine.scripting() != service)
            return null;
        return of(engine);
    }

    // The entities whose scripts run, the innermost last: a callback, or a call of the game

    private Entity[] callers = new Entity[8];
    private int callerCount;

    /** A callback or a call of the game of a script of this entity begins: {@link #leave()} in a finally. */
    void enter(Entity entity) {
        if (callerCount == callers.length)
            callers = Arrays.copyOf(callers, callerCount * 2);
        callers[callerCount++] = entity;
    }

    void leave() {
        callers[--callerCount] = null;
    }

    /** The entity whose script runs the innermost, {@code null} outside of a call of an entity. */
    Entity caller() {
        return callerCount == 0 ? null : callers[callerCount - 1];
    }

    // Handles

    /**
     * The handle of the entity for the scripts, given at the first call; its table is made when a script meets it.
     * 0 ({@code nil} for a script) for an entity in no world: removed (a sender of a signal still queued) or never
     * added, it would never leave a world to release its handle.
     */
    long handle(Entity entity) {
        if (entity.place() == Entity.FREE)
            return 0;
        long handle = handles.handle(entity);
        entity.setScripts(this);
        return handle;
    }

    /** The entity of a handle, {@code null} for a handle released. */
    Entity entity(long handle) {
        return handles.get(handle);
    }

    /** The entity left its world: its handle and its table are no longer its. */
    void release(Entity entity) {
        long handle = handles.release(entity);
        entity.setScripts(null);
        if (handle == 0 || glue.isReleased())
            return;
        releaseFunction.call().arg(handle).invoke();
    }

    /** The handles given and not released. */
    int liveHandles() {
        return handles.size();
    }

    /** The tables of entities the glue holds. */
    int liveTables() {
        IScriptCall call = countFunction.call();
        if (!call.invoke(1))
            return -1;
        return (int) call.integer(0);
    }

    /** The table of the entity (made bare at its first meeting), as a new handle the caller releases. */
    IScriptRef table(Entity entity) {
        IScriptCall call = entityFunction.call().arg(handle(entity));
        if (!call.invoke(1))
            return null;
        return call.ref(0);
    }

    // Types and instances

    /** What glue.type answers: the metatable of the entities of a script and its callbacks, or why it is refused. */
    static final class Type {
        final IScriptRef meta;
        final int callbacks;
        final String failure;

        Type(IScriptRef meta, int callbacks, String failure) {
            this.meta = meta;
            this.callbacks = callbacks;
            this.failure = failure;
        }
    }

    static final int INIT = 1;
    static final int UPDATE = 2;
    static final int DRAW = 4;
    static final int ON_SIGNAL = 8;
    static final int ON_REMOVED = 16;

    /**
     * The entities of one script: its type (metatable and callbacks, or why it is refused), made at its first entity
     * and made again once its script is reloaded; the entities that use it, for the commands.
     */
    static final class ScriptType {
        final ScriptData data;
        final int version;
        final IScriptRef meta;
        final int callbacks;
        final String failure;
        final IScriptFunction init;
        final IScriptFunction update;
        final IScriptFunction draw;
        final IScriptFunction onSignal;
        final IScriptFunction onRemoved;
        // The names of the signals whose value a script could not receive (one WARNING each)
        final Set<String> unreadableSignals = new HashSet<>();
        int entities;
        int disabled;

        ScriptType(ScriptData data, Type type) {
            this.data = data;
            version = data.getVersion();
            meta = type.meta;
            callbacks = type.callbacks;
            failure = type.failure;
            init = callback(INIT, "init");
            update = callback(UPDATE, "update");
            draw = callback(DRAW, "draw");
            onSignal = callback(ON_SIGNAL, "onSignal");
            onRemoved = callback(ON_REMOVED, "onRemoved");
        }

        private IScriptFunction callback(int bit, String name) {
            return (callbacks & bit) != 0 ? data.function(name) : null;
        }

        String name() {
            return data.getDataName();
        }
    }

    // The types by script, in their order of creation
    private final Map<ScriptData, ScriptType> types = new LinkedHashMap<>();

    /** The type of the entities of a script loaded, made at the first call and again after a reload of the script. */
    ScriptType typeOf(ScriptData data) {
        ScriptType type = types.get(data);
        if (type != null && type.version == data.getVersion())
            return type;
        if (type != null && type.meta != null && !type.meta.isReleased())
            type.meta.release();
        IScriptRef value = data.value();
        ScriptType made = new ScriptType(data, value == null
                ? new Type(null, 0, data.path() + ": the script has no value (no script runs)")
                : type(value, data.path()));
        if (type != null) {
            made.entities = type.entities;
            made.disabled = type.disabled;
        }
        types.put(data, made);
        return made;
    }

    /** The types made so far, in their order. */
    Collection<ScriptType> types() {
        return types.values();
    }

    /** The type of the entities of the value a script file returns. */
    Type type(IScriptRef script, String file) {
        IScriptCall call = typeFunction.call().arg(script).arg(file);
        if (!call.invoke(3))
            return new Type(null, 0, service.lastError());
        if (call.isNone(0)) {
            String failure = call.string(2);
            return new Type(null, 0, failure == null ? file + ": refused" : failure);
        }
        long callbacks = call.integer(1);
        return new Type(call.ref(0), (int) callbacks, null);
    }

    /** A new table of the values of self.props, filled by {@link #prop} and {@link #nested}; released by the caller. */
    IScriptRef props() {
        IScriptCall call = propsFunction.call();
        if (!call.invoke(1))
            throw new IllegalStateException(service.lastError());
        return call.ref(0);
    }

    /** One value of self.props: a kind of {@link #NIL} to {@link #LINK} with its integer, number or text. */
    void prop(IScriptRef values, String name, int kind, long integer, double number, String text) {
        propFunction.call().arg(values).arg(name).arg((long) kind).arg(integer).arg(number).arg(text).invoke();
    }

    /** The values of a nested class of self.props, released by the caller. */
    IScriptRef nested(IScriptRef values, String name) {
        IScriptCall call = nestedFunction.call().arg(values).arg(name);
        if (!call.invoke(1))
            throw new IllegalStateException(service.lastError());
        return call.ref(0);
    }

    /**
     * The table of an entity of a script, its handle given; released by the caller (the glue keeps it while the
     * entity is in its world).
     *
     * @return null when the glue failed (logged)
     */
    IScriptRef instance(IScriptRef meta, Entity entity, IScriptRef values, boolean hasMapId) {
        IScriptCall call = instanceFunction.call().arg(meta).arg(handle(entity)).arg(values).arg(hasMapId);
        if (!call.invoke(1))
            return null;
        return call.ref(0);
    }

    /**
     * Calls the callback onSignal of a script: (self, name, value, sender).
     *
     * @return false when the script failed (logged)
     */
    boolean signal(IScriptFunction callback, IScriptRef self, int name, Object value, Entity sender) {
        IScriptCall call = signalFunction.call().arg(callback).arg(self).argSymbol(name);
        if (value == null) {
            call.arg((long) NIL).arg(0L).arg(0.0).argNone();
        } else if (value instanceof Boolean) {
            call.arg((long) ((Boolean) value ? TRUE : FALSE)).arg(0L).arg(0.0).argNone();
        } else if (value instanceof Integer || value instanceof Long || value instanceof Short
                || value instanceof Byte) {
            call.arg((long) INTEGER).arg(((Number) value).longValue()).arg(0.0).argNone();
        } else if (value instanceof Float || value instanceof Double) {
            call.arg((long) FLOAT).arg(0L).arg(((Number) value).doubleValue()).argNone();
        } else if (value instanceof String) {
            call.arg((long) TEXT).arg(0L).arg(0.0).arg((String) value);
        } else if (value instanceof Entity) {
            call.arg((long) ENTITY).arg(handle((Entity) value)).arg(0.0).argNone();
        } else {
            call.arg((long) NIL).arg(0L).arg(0.0).argNone();
        }
        call.arg(sender == null ? 0L : handle(sender));
        return call.invoke();
    }

    /** True for a value of a signal a script receives as it is (else {@code nil}). */
    static boolean IsScriptValue(Object value) {
        return value == null || value instanceof Boolean || value instanceof Integer || value instanceof Long
                || value instanceof Short || value instanceof Byte || value instanceof Float
                || value instanceof Double || value instanceof String || value instanceof Entity;
    }

    // The functions of Java of the glue

    private Entity entityOf(IHostCall call) {
        Entity entity = handles.get(call.integer(0));
        if (entity == null)
            throw new ScriptException("entity removed");
        return entity;
    }

    private String nameOf(IHostCall call, int index) {
        return service.symbolName(call.intValue(index));
    }

    // The value given at these four arguments: kind, integer, number, text
    private Object valueOf(IHostCall call, int kindIndex) {
        int kind = call.intValue(kindIndex);
        switch (kind) {
            case NIL:
                return null;
            case FALSE:
                return false;
            case TRUE:
                return true;
            case INTEGER: {
                long value = call.integer(kindIndex + 1);
                if (value == (int) value)
                    return (int) value;
                return value;
            }
            case FLOAT:
                return (float) call.number(kindIndex + 2);
            case TEXT:
                return call.string(kindIndex + 3);
            case ENTITY: {
                Entity entity = handles.get(call.integer(kindIndex + 1));
                if (entity == null)
                    throw new ScriptException("entity removed (given as a value)");
                return entity;
            }
            default:
                throw new ScriptException("unknown kind of value " + kind);
        }
    }

    // The signature of a value given: kind, integer, number, text
    private static ScriptSignature withValue(ScriptSignature signature) {
        return signature.argument("kind", EScriptType.INTEGER).argument("integer", EScriptType.INTEGER)
                .argument("number", EScriptType.NUMBER).optional("text", EScriptType.STRING);
    }

    private static ScriptSignature withHandle(String description) {
        return ScriptSignature.of(description).argument("self", EScriptType.INTEGER);
    }

    private List<HostFunction> hostFunctions() {
        List<HostFunction> functions = new ArrayList<>();
        add(functions, "x", withHandle("The left side, units").returns("x", EScriptType.NUMBER),
                call -> call.result((double) entityOf(call).x()));
        add(functions, "y", withHandle("The top side, units").returns("y", EScriptType.NUMBER),
                call -> call.result((double) entityOf(call).y()));
        add(functions, "width", withHandle("The width, units").returns("width", EScriptType.NUMBER),
                call -> call.result((double) entityOf(call).width()));
        add(functions, "height", withHandle("The height, units").returns("height", EScriptType.NUMBER),
                call -> call.result((double) entityOf(call).height()));
        add(functions, "setPosition", withHandle("Places the top left corner, units")
                        .argument("x", EScriptType.NUMBER).argument("y", EScriptType.NUMBER),
                call -> entityOf(call).setPosition((float) call.number(1), (float) call.number(2)));
        add(functions, "moveBy", withHandle("Moves the entity, units")
                        .argument("dx", EScriptType.NUMBER).argument("dy", EScriptType.NUMBER),
                call -> entityOf(call).moveBy((float) call.number(1), (float) call.number(2)));
        add(functions, "name", withHandle("The name").returnsOptional("name", EScriptType.STRING),
                call -> call.result(entityOf(call).name()));
        add(functions, "id", withHandle("The identifier map#object").returnsOptional("id", EScriptType.STRING),
                call -> {
                    EntityId id = entityOf(call).id();
                    call.result(id == null ? null : id.toString());
                });
        add(functions, "send", withValue(withHandle("Sends a signal through a link")
                        .argument("property", EScriptType.INTEGER).argument("signal", EScriptType.INTEGER))
                        .returns("sent", EScriptType.BOOLEAN),
                call -> {
                    Entity entity = signaling(call);
                    call.result(entity.send(nameOf(call, 1), nameOf(call, 2), valueOf(call, 3)));
                });
        add(functions, "emit", withValue(withHandle("Sends a signal to every link")
                        .argument("signal", EScriptType.INTEGER)).returns("count", EScriptType.INTEGER),
                call -> {
                    Entity entity = signaling(call);
                    call.result((long) entity.emit(nameOf(call, 1), valueOf(call, 2)));
                });
        add(functions, "publish", withValue(withHandle("Publishes a topic of the bus")
                        .argument("topic", EScriptType.INTEGER)),
                call -> {
                    Entity entity = signaling(call);
                    entity.world().signals().publish(nameOf(call, 1), valueOf(call, 2), entity);
                });
        add(functions, "subscribe", withHandle("Subscribes to a topic of the bus")
                        .argument("topic", EScriptType.INTEGER),
                call -> {
                    Entity entity = inWorld(call);
                    entity.world().signals().subscribe(nameOf(call, 1), entity);
                });
        add(functions, "unsubscribe", withHandle("Unsubscribes from a topic of the bus")
                        .argument("topic", EScriptType.INTEGER).returns("was", EScriptType.BOOLEAN),
                call -> {
                    Entity entity = inWorld(call);
                    call.result(entity.world().signals().unsubscribe(nameOf(call, 1), entity));
                });
        add(functions, "destroy", withHandle("Removes the entity from its world")
                        .returns("removed", EScriptType.BOOLEAN),
                call -> call.result(entityOf(call).removeFromWorld()));
        add(functions, "removeForGood", withHandle("Removes the entity for good"),
                call -> {
                    Entity entity = entityOf(call);
                    if (entity.id() == null)
                        throw new ScriptException("removeForGood: the entity has no map id");
                    entity.removeForGood();
                });
        add(functions, "attachTo", withHandle("Carried by another entity").argument("carrier", EScriptType.ENTITY)
                        .argument("offsetX", EScriptType.NUMBER).argument("offsetY", EScriptType.NUMBER),
                call -> {
                    Entity entity = entityOf(call);
                    Entity carrier = handles.get(call.handle(1));
                    if (carrier == null)
                        throw new ScriptException("attachTo: the carrier is removed");
                    try {
                        entity.attachTo(carrier, (float) call.number(2), (float) call.number(3));
                    } catch (IllegalStateException | IllegalArgumentException e) {
                        throw new ScriptException("attachTo: " + e.getMessage());
                    }
                });
        add(functions, "detach", withHandle("No longer carried"), call -> entityOf(call).detach());
        add(functions, "link", withHandle("The handle of the entity of a link, 0 for none")
                        .argument("property", EScriptType.INTEGER).returns("handle", EScriptType.INTEGER),
                call -> {
                    Entity target = entityOf(call).link(nameOf(call, 1));
                    call.result(target == null ? 0L : handle(target));
                });
        add(functions, "savedGet", withHandle("A value of the saved state").argument("key", EScriptType.INTEGER)
                        .returns("kind", EScriptType.INTEGER).returns("integer", EScriptType.INTEGER)
                        .returns("number", EScriptType.NUMBER).returnsOptional("text", EScriptType.STRING),
                call -> savedGet(call, saved(call).get(nameOf(call, 1))));
        add(functions, "savedSet", withValue(withHandle("Writes a value of the saved state")
                        .argument("key", EScriptType.INTEGER)),
                call -> savedSet(saved(call), nameOf(call, 1), call));
        return functions;
    }

    private static void add(List<HostFunction> functions, String name, ScriptSignature signature,
                            IHostFunction body) {
        functions.add(new HostFunction("entity", name, signature, body, Identifier.ENGINE_NAMESPACE));
    }

    private Entity inWorld(IHostCall call) {
        Entity entity = entityOf(call);
        if (entity.world() == null)
            throw new ScriptException("the entity is in no world");
        return entity;
    }

    // An entity that sends a signal: in a world, and not in the init of its script
    private Entity signaling(IHostCall call) {
        Entity entity = inWorld(call);
        ISignalGuard guard = entity.component(ISignalGuard.class);
        if (guard != null && guard.refusesSignals())
            throw new ScriptException("no signal is sent from init (the entities of the map may not be awake yet): "
                    + "send it from update or onSignal");
        return entity;
    }

    /** A component that refuses the signals of its entity for a while (the init of a script). */
    interface ISignalGuard {
        boolean refusesSignals();
    }

    private EntityState saved(IHostCall call) {
        Entity entity = entityOf(call);
        if (entity.id() == null)
            throw new ScriptException("self.saved: the entity has no map id (only an entity of a map has a saved "
                    + "state)");
        if (entity.world() == null)
            throw new ScriptException("self.saved: the entity is in no world");
        return entity.state();
    }

    private static void savedGet(IHostCall call, Object value) {
        if (value instanceof Boolean) {
            call.result((long) ((Boolean) value ? TRUE : FALSE));
            call.result(0L);
            call.result(0.0);
            call.result((String) null);
        } else if (value instanceof Integer) {
            call.result((long) INTEGER);
            call.result(((Integer) value).longValue());
            call.result(0.0);
            call.result((String) null);
        } else if (value instanceof Float) {
            call.result((long) FLOAT);
            call.result(0L);
            call.result(((Float) value).doubleValue());
            call.result((String) null);
        } else if (value instanceof String) {
            call.result((long) TEXT);
            call.result(0L);
            call.result(0.0);
            call.result((String) value);
        } else {
            call.result((long) NIL);
            call.result(0L);
            call.result(0.0);
            call.result((String) null);
        }
    }

    private static void savedSet(EntityState state, String key, IHostCall call) {
        int kind = call.intValue(2);
        switch (kind) {
            case NIL:
                state.remove(key);
                return;
            case FALSE:
            case TRUE:
                state.setBool(key, kind == TRUE);
                return;
            case INTEGER: {
                long value = call.integer(3);
                if (value != (int) value)
                    throw new ScriptException("self.saved." + key + ": " + value + " is beyond the integers kept "
                            + "(32 bits)");
                state.setInt(key, (int) value);
                return;
            }
            case FLOAT:
                state.setFloat(key, (float) call.number(4));
                return;
            case TEXT:
                state.setString(key, call.string(5));
                return;
            default:
                throw new ScriptException("self.saved." + key + ": an entity cannot be saved");
        }
    }
}
