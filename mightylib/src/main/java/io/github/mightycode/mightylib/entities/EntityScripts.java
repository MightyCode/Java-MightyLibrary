package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.EPropertyType;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.MapPropertyList;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.IHostFunction;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.IScriptService;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
    // A list of objects of self.props: its entities, read at each access
    static final int LINKS = 8;

    private final LuaScriptService service;
    private final ScriptHandles<Entity> handles = ScriptHandles.Entities();
    private final ScriptHandles<EntityComponent> componentHandles = ScriptHandles.Components();
    private final IScriptRef glue;
    private final IScriptFunction typeFunction;
    private final IScriptFunction rebindFunction;
    private final IScriptFunction componentsChangedFunction;
    private final IScriptFunction propsFunction;
    private final IScriptFunction propFunction;
    private final IScriptFunction nestedFunction;
    private final IScriptFunction instanceFunction;
    private final IScriptFunction entityFunction;
    private final IScriptFunction releaseFunction;
    private final IScriptFunction signalFunction;
    private final IScriptFunction hitFunction;
    private final IScriptFunction countFunction;
    private final IScriptFunction classMethodFunction;
    private final IScriptFunction componentNameFunction;
    private final IScriptFunction componentFunctionFunction;
    private final IScriptFunction releaseComponentFunction;
    private final IScriptFunction declareFunction;
    private final IScriptFunction objectResultFunction;

    private final EntityScriptApi api;
    // The declaration the glue fills (declareValue), null between two; the components made by the declarations of
    // the current call of glue.declare, added to the entity once all are made
    private DeclaredFields declaring;
    private int declaringIndex = -1;
    private final List<EntityComponent> declared = new ArrayList<>();
    // The methods of the registry that have a body, each with its Lua function
    private final List<EntityMethod> boundMethods = new ArrayList<>();
    private final List<IScriptRef> boundFunctions = new ArrayList<>();
    // The callbacks declared, by name: their bit in the masks of the types is 1 << index
    private final Map<String, Integer> callbackIndices = new HashMap<>();
    // The classes of the entities met by the scripts: the id the glue knows them by is the index
    private final Map<Class<?>, Integer> classIds = new HashMap<>();
    private final List<Class<? extends Entity>> classes = new ArrayList<>();
    // The classes of components declared, by index of declaration, and their functions with their Lua functions
    private final Map<Class<?>, Integer> declarations = new HashMap<>();
    private final List<List<IScriptRef>> componentFunctions = new ArrayList<>();
    // A class of component -> the index of its nearest declared class, -1 for none (filled when met)
    private final Map<Class<?>, Integer> nearestDeclarations = new HashMap<>();
    // The names of their own (EntityComponent.setScriptName) the glue knows
    private final Set<String> componentNames = new HashSet<>();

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
                holder.scripts = new EntityScripts((LuaScriptService) service, source,
                        engine.registrations().entityScripting());
            }
        }
        return holder;
    }

    /**
     * @param api the methods and the callbacks declared by the plugins
     * @throws ScriptException when the glue fails
     */
    EntityScripts(LuaScriptService service, byte[] glueSource, EntityScriptApi api) {
        this.api = Objects.requireNonNull(api, "api");
        this.service = Objects.requireNonNull(service, "service");
        // One per state: the glue fills the table of the handles the functions of the registry read
        if (service.attachment(EntityScripts.class) != null)
            throw new IllegalStateException("The script service already has the scripts of its entities");
        glue = service.loadGlue(GLUE_FILE, glueSource, hostFunctions());
        service.attach(EntityScripts.class, this);
        try {
            typeFunction = required("type");
            rebindFunction = required("rebind");
            componentsChangedFunction = required("componentsChanged");
            propsFunction = required("props");
            propFunction = required("prop");
            nestedFunction = required("nested");
            instanceFunction = required("instance");
            entityFunction = required("entity");
            releaseFunction = required("release");
            signalFunction = required("signal");
            hitFunction = required("hit");
            countFunction = required("count");
            classMethodFunction = required("classMethod");
            componentNameFunction = required("componentName");
            componentFunctionFunction = required("componentFunction");
            releaseComponentFunction = required("releaseComponent");
            declareFunction = required("declare");
            objectResultFunction = required("objectResult");

            IScriptFunction reserve = required("reserve");
            for (EntityMethod method : api.methods()) {
                reserve.call().arg(method.name()).arg(method.isField() ? "field" : "method").invoke();
                if (method.isDocOnly())
                    continue;
                boundMethods.add(method);
                boundFunctions.add(service.bindMethod(HostFunction.Method(method.name(), method.signature(),
                        call -> invoke(method, call), method.plugin())));
            }
            List<ScriptedComponent> components = api.components();
            for (int index = 0; index < components.size(); ++index) {
                ScriptedComponent component = components.get(index);
                declarations.put(component.type(), index);
                componentNameFunction.call().arg(component.name()).arg(true).invoke();
                List<IScriptRef> bound = new ArrayList<>();
                for (ScriptedComponent.Function function : component.functions()) {
                    bound.add(service.bindMethod(HostFunction.ComponentMethod(component.name(), function.name(),
                            function.signature(), call -> invoke(component, function, call), function.plugin())));
                }
                componentFunctions.add(bound);
            }
            IScriptFunction declarable = required("declarable");
            IScriptFunction declarableField = required("declarableField");
            List<ScriptDeclarable> declarables = api.declarables();
            for (int index = 0; index < declarables.size(); ++index) {
                ScriptDeclarable entry = declarables.get(index);
                declarable.call().arg(entry.name()).arg(index).invoke();
                for (ScriptFields.Field field : entry.fields().fields())
                    declarableField.call().arg(entry.name()).arg(field.name()).arg(field.type().ordinal())
                            .invoke();
            }
            IScriptFunction callback = required("callback");
            List<EntityCallback> callbacks = api.callbacks();
            for (int index = 0; index < callbacks.size(); ++index) {
                callbackIndices.put(callbacks.get(index).name(), index);
                callback.call().arg(callbacks.get(index).name()).invoke();
            }
            service.addFileListener(new LuaScriptService.IFileListener() {
                @Override
                public void running(String file) {
                    // The type takes the new version at its next use (current)
                }

                @Override
                public void ran(String file, boolean ok) {
                    // A version that fails keeps the previous one: a restart asked for it ends with it
                    if (!ok)
                        cancelRestart(file);
                }

                @Override
                public void unloaded(String file) {
                    releaseTypes(file);
                }
            });
        } catch (RuntimeException e) {
            // A glue that does not start: the next try reports its own error, not "already has the scripts"
            service.detach(EntityScripts.class, this);
            throw e;
        }
    }

    // A method of the registry called by a script: self in its world, of the class of the method
    private void invoke(EntityMethod method, IHostCall call) {
        Entity entity = handles.get(call.receiver());
        if (entity == null)
            throw new ScriptException("entity removed");
        if (entity.place() == Entity.PENDING_ADD)
            throw new ScriptException("self:" + method.name() + ": not in its world yet (it enters at the end of "
                    + "this update)");
        if (!method.type().isInstance(entity))
            throw new ScriptException("self:" + method.name() + ": a method of " + Entity.TypeName(method.type())
                    + ", not of " + entity);
        method.invoke(entity, call);
    }

    // A function of a component called by a script: the component on its entity, of the class of the declaration
    private static void invokeOn(EntityComponent component, ScriptedComponent declaration,
                                 ScriptedComponent.Function function, IHostCall call) {
        if (!declaration.type().isInstance(component))
            throw new ScriptException(declaration.name() + ":" + function.name() + ": a function of "
                    + Entity.TypeName(declaration.type()) + ", not of " + component);
        function.invoke(component, call);
    }

    private void invoke(ScriptedComponent declaration, ScriptedComponent.Function function, IHostCall call) {
        EntityComponent component = componentHandles.get(call.receiver());
        if (component == null)
            throw new ScriptException("component removed");
        invokeOn(component, declaration, function, call);
    }

    // The index of the nearest declared class of a class of component, -1 for none
    private int declarationOf(Class<?> type) {
        Integer found = nearestDeclarations.get(type);
        if (found != null)
            return found;
        int index = -1;
        for (Class<?> above = type; above != null && index < 0; above = above.getSuperclass()) {
            Integer declared = declarations.get(above);
            if (declared != null)
                index = declared;
        }
        nearestDeclarations.put(type, index);
        return index;
    }

    /** The name the scripts see a component by, {@code null} for a component they do not see. */
    String scriptNameOf(EntityComponent component) {
        int declaration = declarationOf(component.getClass());
        if (declaration < 0)
            return null;
        return component.scriptName() != null ? component.scriptName() : api.components().get(declaration).name();
    }

    /** A name of its own of a component, which the glue reads as a sub-object from now on. */
    void knowComponentName(String name) {
        if (componentNames.add(name) && !glue.isReleased())
            componentNameFunction.call().arg(name).arg(false).invoke();
    }

    /** The component left its entity or its world: its sub-object is dead. */
    void releaseComponent(EntityComponent component) {
        long handle = componentHandles.release(component);
        if (handle == 0 || glue.isReleased())
            return;
        releaseComponentFunction.call().arg(handle).invoke();
    }

    /** The handles of components given and not released. */
    int liveComponentHandles() {
        return componentHandles.size();
    }

    // The component of this name a script reads (self.sprite): its handle and its declaration, 0 for none
    private void component(IHostCall call) {
        Entity entity = entityOf(call);
        String name = nameOf(call, 1);
        EntityComponent found = null;
        int foundDeclaration = -1;
        List<EntityComponent> components = entity.components();
        for (int index = 0; index < components.size(); ++index) {
            EntityComponent component = components.get(index);
            if (component.isDetached() || !name.equals(scriptNameOf(component)))
                continue;
            if (found == null) {
                found = component;
                foundDeclaration = declarationOf(component.getClass());
            } else if (!component.hiddenReported()) {
                component.setHiddenReported();
                Logger.Warn(Logger.CATEGORY_SCRIPTS, entity + ": the scripts see the component " + found + " as "
                        + name + ", not the next one (" + component + "): give it a name of its own with "
                        + "setScriptName before adding it");
            }
        }
        if (found == null) {
            call.result(0L);
            call.result(0L);
            return;
        }
        call.result(componentHandles.handle(found));
        call.result(foundDeclaration);
    }

    // The glue makes the functions of the sub-objects of a declaration: its own, then those of the declared classes
    // above it that it does not have
    private void fillComponent(int declaration) {
        Set<String> given = new HashSet<>();
        for (Class<?> above = api.components().get(declaration).type(); above != null;
             above = above.getSuperclass()) {
            Integer declared = declarations.get(above);
            if (declared == null)
                continue;
            List<ScriptedComponent.Function> functions = api.components().get(declared).functions();
            for (int index = 0; index < functions.size(); ++index) {
                if (given.add(functions.get(index).name()))
                    componentFunctionFunction.call().arg(declaration).arg(functions.get(index).name())
                            .arg(componentFunctions.get(declared).get(index)).invoke();
            }
        }
    }

    // The id of the class of an entity, given at its first meeting
    private long classOf(Entity entity) {
        Integer id = classIds.get(entity.getClass());
        if (id != null)
            return id;
        int made = classes.size();
        classes.add(entity.getClass());
        classIds.put(entity.getClass(), made);
        return made;
    }

    // The table of an entity is made: the names of its components the glue reads as sub-objects
    private long meet(Entity entity) {
        List<EntityComponent> components = entity.components();
        for (int index = 0; index < components.size(); ++index) {
            String name = components.get(index).scriptName();
            if (name != null)
                knowComponentName(name);
        }
        return classOf(entity);
    }

    // The glue makes the methods of a class: those of the registry whose class is the class or one above
    private void fillClass(int id) {
        Class<? extends Entity> type = classes.get(id);
        for (int index = 0; index < boundMethods.size(); ++index) {
            if (boundMethods.get(index).type().isAssignableFrom(type))
                classMethodFunction.call().arg(id).arg(boundMethods.get(index).name())
                        .arg(boundFunctions.get(index)).invoke();
        }
    }

    /** The index of a declared callback (its bit in the masks: 1 << index), -1 for a name that is not one. */
    int callbackIndex(String name) {
        Integer index = callbackIndices.get(name);
        return index == null ? -1 : index;
    }

    /** The names of the callbacks declared, for a message. */
    String callbackNames() {
        StringBuilder names = new StringBuilder();
        for (EntityCallback callback : api.callbacks()) {
            if (names.length() > 0)
                names.append(", ");
            names.append(callback.name());
        }
        return names.toString();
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

    /**
     * The entity left its world (or was removed before it entered): its handle and its table are no longer its, the
     * table its script made before it entered dies ({@link ScriptComponent#reserve}).
     */
    void release(Entity entity) {
        List<EntityComponent> components = entity.components();
        for (int index = 0; index < components.size(); ++index) {
            EntityComponent component = components.get(index);
            releaseComponent(component);
            if (component instanceof ScriptComponent && !component.isAttached())
                ((ScriptComponent) component).forget();
        }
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

    /**
     * What glue.type answers: what makes the metatables of the entities of a script and the bits of its callbacks,
     * or why it is refused; the functions that look like callbacks and are none, one line each, or null.
     */
    static final class Type {
        final IScriptRef meta;
        final long callbacks;
        final String failure;
        final String warnings;
        // The script declares components for its entities
        final boolean declares;

        // The table the script returned, a handle of the type (its functions are read from it); null when refused
        final IScriptRef script;

        Type(IScriptRef meta, long callbacks, String failure, String warnings) {
            this(meta, callbacks, failure, warnings, false, null);
        }

        Type(IScriptRef meta, long callbacks, String failure, String warnings, boolean declares, IScriptRef script) {
            this.meta = meta;
            this.callbacks = callbacks;
            this.failure = failure;
            this.warnings = warnings;
            this.declares = declares;
            this.script = script;
        }
    }

    /**
     * The entities of one script: its type (metatable and callbacks, or why it is refused), made at its first entity
     * and kept for the script, whatever its version: a new version of the script is rebound to it ({@link #current}),
     * so that the entities keep their tables and find the new code. The entities that use it, for the commands.
     */
    final class ScriptType {
        final ScriptData data;
        // The version of the data last read (taken or refused): -1 before the first
        int version = -1;
        // Increased at each new version taken after the first: an entity that saw another one has its reload step
        int generation;
        // The next version taken runs init again for every entity, in place of onReload (restart)
        boolean restartPending;
        // The generation whose entities run init again, -1 for none
        int restartGeneration = -1;
        // A version was taken (or refused at the first read): the next one is a reload
        private boolean taken;
        IScriptRef meta;
        // The table of the version taken, a handle of the type: its functions are read from it, so that a version
        // refused keeps the previous one alive
        private IScriptRef script;
        long callbacks;
        String failure;
        // The script declares components for its entities (components)
        boolean declares;
        IScriptFunction init;
        IScriptFunction update;
        IScriptFunction draw;
        IScriptFunction onSignal;
        IScriptFunction onRemoved;
        IScriptFunction onAnimationEvent;
        IScriptFunction onAnimationEnd;
        IScriptFunction onHit;
        IScriptFunction onHitLanded;
        IScriptFunction onReload;
        // The functions of the version taken asked so far, null for one it does not define
        private final Map<String, IScriptFunction> functions = new HashMap<>();
        // The names of the signals whose value a script could not receive (one WARNING each)
        final Set<String> unreadableSignals = new HashSet<>();
        int entities;
        int disabled;

        ScriptType(ScriptData data) {
            this.data = data;
        }

        // Takes a version read (or why it is refused): the functions of the previous one are released after
        private void take(Type read) {
            IScriptRef previous = script;
            List<IScriptFunction> previousFunctions = new ArrayList<>(functions.values());
            if (taken) {
                ++generation;
                if (restartPending)
                    restartGeneration = generation;
            }
            taken = true;
            restartPending = false;
            if (read.meta != null)
                meta = read.meta;
            script = read.script;
            callbacks = read.callbacks;
            failure = read.failure;
            declares = read.declares;
            functions.clear();
            init = callback("init");
            update = callback("update");
            draw = callback("draw");
            onSignal = callback("onSignal");
            onRemoved = callback("onRemoved");
            onAnimationEvent = callback("onAnimationEvent");
            onAnimationEnd = callback("onAnimationEnd");
            onHit = callback("onHit");
            onHitLanded = callback("onHitLanded");
            onReload = callback("onReload");
            for (IScriptFunction function : previousFunctions) {
                if (function != null)
                    function.release();
            }
            if (previous != null)
                previous.release();
        }

        // The script is unloaded for good: its handles released, no callback left
        void release() {
            for (IScriptFunction function : functions.values()) {
                if (function != null)
                    function.release();
            }
            functions.clear();
            if (script != null)
                script.release();
            script = null;
            if (meta != null)
                meta.release();
            meta = null;
            callbacks = 0;
            init = null;
            update = null;
            draw = null;
            onSignal = null;
            onRemoved = null;
            onAnimationEvent = null;
            onAnimationEnd = null;
            onHit = null;
            onHitLanded = null;
            onReload = null;
        }

        /**
         * A function of the version of the script the entities run, owned by the type (the same handle until the
         * next version); null when it does not define it.
         */
        IScriptFunction function(String name) {
            if (script == null)
                return null;
            if (functions.containsKey(name))
                return functions.get(name);
            IScriptFunction function = script.function(name);
            functions.put(name, function);
            return function;
        }

        // A callback of the engine the script defines; null for one it does not define, or that is not declared
        private IScriptFunction callback(String name) {
            return defines(callbackIndex(name)) ? function(name) : null;
        }

        /** True when the script defines the callback of this index ({@link #callbackIndex}); false for -1. */
        boolean defines(int callback) {
            return callback >= 0 && (callbacks & (1L << callback)) != 0;
        }

        String name() {
            return data.getDataName();
        }
    }

    // The types by script, in their order of creation
    private final Map<ScriptData, ScriptType> types = new LinkedHashMap<>();

    /**
     * The type of the entities of a script loaded, made at the first call and the same for the script afterwards,
     * brought to its current version ({@link #current}).
     */
    ScriptType typeOf(ScriptData data) {
        ScriptType type = types.get(data);
        if (type == null) {
            type = new ScriptType(data);
            types.put(data, type);
        }
        current(type);
        return type;
    }

    /**
     * Brings a type to the version of its script, once the script was reloaded: its metatables find their methods in
     * the new table, its callbacks are those of the new version. A version refused (a field with the name of a method
     * of the entities) leaves the previous one in place, with a WARNING. Main thread.
     *
     * @return true when a new version was taken
     */
    boolean current(ScriptType type) {
        int version = type.data.getVersion();
        if (type.version == version)
            return false;
        type.version = version;
        IScriptRef value = type.data.value();
        String path = type.data.path();
        Type read;
        if (value == null)
            read = new Type(null, 0, path + ": the script has no value (no script runs)", null);
        else if (type.meta == null)
            read = type(value, path);
        else
            read = rebind(type.meta, value, path);
        if (read.warnings != null) {
            for (String warning : read.warnings.split("\n"))
                Logger.Warn(Logger.CATEGORY_SCRIPTS, warning);
        }
        if (read.failure != null && type.script != null && value != null) {
            Logger.Warn(Logger.CATEGORY_SCRIPTS, read.failure + " (the new version is refused: the entities keep the "
                    + "previous one)");
            // A restart asked for this version ends with it
            type.restartPending = false;
            return false;
        }
        type.take(read);
        return true;
    }

    /**
     * The next version of the script taken runs {@code init} again for every entity of the script, in place of
     * {@code onReload}: a reload with restart. Nothing for a script no entity used yet. Main thread.
     */
    void restart(ScriptData data) {
        ScriptType type = types.get(data);
        if (type != null)
            type.restartPending = true;
    }

    /** The components the script of a type declares for an entity differ from those it declared before. */
    boolean componentsChanged(ScriptType type, IScriptRef self) {
        IScriptCall call = componentsChangedFunction.call().arg(type.meta).arg(self);
        // A failure of the glue: made again, the declaration says why
        return !call.invoke(1) || call.bool(0);
    }

    // A script unloaded for good: the handles of its type are released and the type forgotten (a new one is made if
    // the script is loaded again)
    private void releaseTypes(String file) {
        types.values().removeIf(type -> {
            if (!type.data.path().equals(file))
                return false;
            type.release();
            return true;
        });
    }

    private void cancelRestart(String file) {
        for (ScriptType type : types.values()) {
            if (type.data.path().equals(file))
                type.restartPending = false;
        }
    }

    /** The types made so far, in their order. */
    Collection<ScriptType> types() {
        return types.values();
    }

    /** The type of the entities of the value a script file returns. */
    Type type(IScriptRef script, String file) {
        IScriptCall call = typeFunction.call().arg(script).arg(file);
        if (!call.invoke(6))
            return new Type(null, 0, service.lastError(), null);
        if (call.isNone(0)) {
            String failure = call.string(2);
            return new Type(null, 0, failure == null ? file + ": refused" : failure, null);
        }
        long callbacks = call.integer(1);
        String warnings = call.isNone(3) ? null : call.string(3);
        boolean declares = call.bool(4);
        return new Type(call.ref(0), callbacks, null, warnings, declares, call.ref(5));
    }

    // A new version of the script of a type (glue.rebind): the type keeps its metatable (meta of the answer null)
    private Type rebind(IScriptRef meta, IScriptRef script, String file) {
        IScriptCall call = rebindFunction.call().arg(meta).arg(script).arg(file);
        if (!call.invoke(5))
            return new Type(null, 0, service.lastError(), null);
        if (!call.isNone(1))
            return new Type(null, 0, call.string(1), null);
        long callbacks = call.integer(0);
        String warnings = call.isNone(2) ? null : call.string(2);
        return new Type(null, callbacks, null, warnings, call.bool(3), call.ref(4));
    }

    /** A new table of the values of self.props, filled by {@link #prop} and {@link #nested}; released by the caller. */
    IScriptRef props() {
        IScriptCall call = propsFunction.call();
        if (!call.invoke(1))
            throw new IllegalStateException(service.lastError());
        return call.ref(0);
    }

    /**
     * One value of self.props: a kind of {@link #NIL} to {@link #LINKS} with its integer, number or text
     * ({@link #LINK} and {@link #LINKS} at the top of self.props only).
     */
    void prop(IScriptRef values, String name, int kind, long integer, double number, String text) {
        propFunction.call().arg(values).arg(name).arg(kind).arg(integer).arg(number).arg(text).invoke();
    }

    /** One element of a list of values of self.props, its index from 1: a kind of {@link #NIL} to {@link #TEXT}. */
    void element(IScriptRef list, int index, int kind, long integer, double number, String text) {
        propFunction.call().arg(list).arg(index).arg(kind).arg(integer).arg(number).arg(text).invoke();
    }

    /**
     * The values of a nested class or a list of values of self.props, seen read-only, named by what in the errors;
     * released by the caller.
     */
    IScriptRef nested(IScriptRef values, String name, String what) {
        IScriptCall call = nestedFunction.call().arg(values).arg(name).arg(what);
        if (!call.invoke(1))
            throw new IllegalStateException(service.lastError());
        return call.ref(0);
    }

    /** The same, as the element of a list of values, its index from 1. */
    IScriptRef nested(IScriptRef list, int index, String what) {
        IScriptCall call = nestedFunction.call().arg(list).arg(index).arg(what);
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
     * Makes the components the script of the entity declares ({@code components}) and adds them to the entity and to
     * components, all or none: a key, a field or a value refused is an error of the script (logged by the service
     * with its context).
     *
     * @return false when the declaration failed
     */
    boolean declare(ScriptType type, IScriptRef self, Entity entity, List<EntityComponent> components) {
        declared.clear();
        declaring = null;
        declaringIndex = -1;
        boolean made = declareFunction.call().arg(type.meta).arg(self).arg(type.data.path())
                .arg(type.data.componentsLine()).invoke();
        declaring = null;
        declaringIndex = -1;
        if (made) {
            for (int i = 0; i < declared.size(); ++i) {
                entity.add(declared.get(i));
                components.add(declared.get(i));
            }
        } else {
            // Those made before the one that is refused
            for (int i = 0; i < declared.size(); ++i)
                declared.get(i).discard();
        }
        declared.clear();
        return made;
    }

    // A value of a field of the declaration being read: its start, or an item of a list
    private void declareValue(IHostCall call) {
        int index = call.intValue(0);
        ScriptDeclarable declarable = api.declarables().get(index);
        if (declaring == null || declaringIndex != index) {
            declaring = new DeclaredFields(declarable.name(), declarable.fields());
            declaringIndex = index;
        }
        ScriptFields.Field field = declarable.fields().fields().get(call.intValue(1));
        int item = call.intValue(2);
        Object value = valueOf(call, 3);
        if (field.type() == EScriptFieldType.STRINGS || field.type() == EScriptFieldType.NUMBERS) {
            if (item == 0)
                declaring.startList(field.name());
            else
                declaring.addItem(field.name(), value);
        } else {
            declaring.set(field.name(), value);
        }
    }

    // The component of the declaration read: made by its reader, kept until all are made; nil or why it is refused
    private void declareComponent(IHostCall call) {
        Entity entity = entityOf(call);
        int index = call.intValue(1);
        ScriptDeclarable declarable = api.declarables().get(index);
        DeclaredFields fields = declaring != null && declaringIndex == index ? declaring
                : new DeclaredFields(declarable.name(), declarable.fields());
        declaring = null;
        declaringIndex = -1;
        for (EntityComponent component : entity.components()) {
            if (!component.isDetached() && declarable.name().equals(scriptNameOf(component))) {
                call.result("the entity already has the component " + component + " under this name (declared "
                        + "twice: by the script and by Java)");
                return;
            }
        }
        EntityComponent component;
        try {
            component = declarable.reader().read(entity, fields);
        } catch (ScriptException e) {
            call.result(e.getMessage());
            return;
        }
        if (component == null)
            throw new IllegalStateException("The reader of the declarable " + declarable.name() + " of "
                    + declarable.plugin() + " made no component");
        declared.add(component);
        call.result(null);
    }

    /**
     * Calls the callback onSignal of a script: (self, name, value, sender).
     *
     * @return false when the script failed (logged)
     */
    boolean signal(IScriptFunction callback, IScriptRef self, int name, Object value, Entity sender) {
        IScriptCall call = signalFunction.call().arg(callback).arg(self).argSymbol(name);
        if (value == null) {
            call.arg(NIL).arg(0L).arg(0.0).argNone();
        } else if (value instanceof Boolean) {
            call.arg((Boolean) value ? TRUE : FALSE).arg(0L).arg(0.0).argNone();
        } else if (value instanceof Integer || value instanceof Long || value instanceof Short
                || value instanceof Byte) {
            call.arg(INTEGER).arg(((Number) value).longValue()).arg(0.0).argNone();
        } else if (value instanceof Float || value instanceof Double) {
            call.arg(FLOAT).arg(0L).arg(((Number) value).doubleValue()).argNone();
        } else if (value instanceof String) {
            call.arg(TEXT).arg(0L).arg(0.0).arg((String) value);
        } else if (value instanceof Entity) {
            call.arg(ENTITY).arg(handle((Entity) value)).arg(0.0).argNone();
        } else {
            call.arg(NIL).arg(0L).arg(0.0).argNone();
        }
        call.arg(sender == null ? 0L : handle(sender));
        return call.invoke();
    }

    /**
     * Calls the callback onHit or onHitLanded of a script: (self, other, damage, attack, dx, dy), other nil for none
     * (a hit simulated) or an entity out of every world.
     */
    boolean hit(IScriptFunction callback, IScriptRef self, Entity other, double damage, int attack, double directionX,
                double directionY) {
        return hitFunction.call().arg(callback).arg(self).arg(other == null ? 0L : handle(other)).arg(damage)
                .argSymbol(attack).arg(directionX).arg(directionY).invoke();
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
        add(functions, "class", withHandle("The id of the class of the entity").returns("class", EScriptType.INTEGER),
                call -> call.result(meet(entityOf(call))));
        add(functions, "component", withHandle("The component of a name: its handle and its declaration, 0 for none")
                        .argument("name", EScriptType.INTEGER).returns("component", EScriptType.INTEGER)
                        .returns("declaration", EScriptType.INTEGER),
                this::component);
        add(functions, "fillComponent", ScriptSignature.of("Gives the functions of a declaration to the glue")
                        .argument("declaration", EScriptType.INTEGER),
                call -> fillComponent(call.intValue(0)));
        add(functions, "declareValue", withValue(ScriptSignature.of("A value of a field of a declaration of "
                        + "components").argument("declarable", EScriptType.INTEGER)
                        .argument("field", EScriptType.INTEGER).argument("item", EScriptType.INTEGER)),
                this::declareValue);
        add(functions, "declareComponent", withHandle("Makes the component of a declaration: nil, or why it is "
                        + "refused").argument("declarable", EScriptType.INTEGER)
                        .returnsOptional("refused", EScriptType.STRING),
                this::declareComponent);
        add(functions, "fillClass", ScriptSignature.of("Gives the methods of a class to the glue")
                        .argument("class", EScriptType.INTEGER),
                call -> fillClass(call.intValue(0)));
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
                    call.result(entity.emit(nameOf(call, 1), valueOf(call, 2)));
                });
        add(functions, "publish", withValue(withHandle("Publishes a topic of the bus")
                        .argument("topic", EScriptType.INTEGER)),
                call -> {
                    Entity entity = signaling(call);
                    entity.world().signals().publish(nameOf(call, 1), valueOf(call, 2), entity);
                });
        add(functions, "link", withHandle("The handle of the entity of a link, 0 for none")
                        .argument("property", EScriptType.INTEGER).returns("handle", EScriptType.INTEGER),
                call -> {
                    Entity target = entityOf(call).link(nameOf(call, 1));
                    call.result(target == null ? 0L : handle(target));
                });
        add(functions, "linkAt", withHandle("The handle of an entity of a list of links (from 1, the entities "
                        + "still linked), 0 past its end").argument("property", EScriptType.INTEGER)
                        .argument("index", EScriptType.INTEGER).returns("handle", EScriptType.INTEGER),
                call -> {
                    Entity target = entityOf(call).linkOf(nameOf(call, 1), call.intValue(2));
                    call.result(target == null ? 0L : handle(target));
                });
        add(functions, "object", withHandle("Makes the table of an object of the map and gives it to the glue "
                        + "(glue.objectResult): the object of the entity (property 0), or the one a property of its "
                        + "object points at (index 0: an object property, from 1: an element of a list of objects); "
                        + "0 past the end, 1 made, 2 none there").argument("property", EScriptType.INTEGER)
                        .argument("index", EScriptType.INTEGER).returns("status", EScriptType.INTEGER),
                call -> call.result(object(entityOf(call), call.intValue(1), call.intValue(2))));
        add(functions, "savedGet", withHandle("A value of the saved state").argument("key", EScriptType.INTEGER)
                        .returns("kind", EScriptType.INTEGER).returns("integer", EScriptType.INTEGER)
                        .returns("number", EScriptType.NUMBER).returnsOptional("text", EScriptType.STRING),
                call -> savedGet(call, saved(call).get(nameOf(call, 1))));
        add(functions, "savedSet", withValue(withHandle("Writes a value of the saved state")
                        .argument("key", EScriptType.INTEGER)),
                call -> savedSet(saved(call), nameOf(call, 1), call));
        return functions;
    }

    // ---- Objects of the map (self.object, self:objectOf, self:objectsOf) ----

    private static final int OBJECT_END = 0;
    private static final int OBJECT_MADE = 1;
    private static final int OBJECT_NONE = 2;

    // The object asked (see the host function "object"), its table given to the glue when there is one
    private int object(Entity entity, int property, int index) {
        MapObject own = entity.mapObject();
        EntityGroup group = entity.group();
        if (own == null || group == null)
            return property == 0 || index > 0 ? OBJECT_END : OBJECT_NONE;
        TileMap map = group.map();
        if (property == 0) {
            giveObject(map, own, group, false, "self.object");
            return OBJECT_MADE;
        }
        String name = nameOf(property);
        MapProperties properties = own.properties();
        EPropertyType type = properties.type(name);
        int id;
        if (type == EPropertyType.OBJECT) {
            if (index > 1)
                return OBJECT_END;
            id = properties.getObject(name, 0);
        } else if (type == EPropertyType.LIST && index > 0) {
            MapPropertyList list = properties.getList(name);
            if (index > list.size())
                return OBJECT_END;
            if (list.type(index - 1) != EPropertyType.OBJECT)
                return OBJECT_NONE;
            id = list.getInt(index - 1, 0);
        } else {
            return index > 0 ? OBJECT_END : OBJECT_NONE;
        }
        MapObject target = map.object(id);
        if (target == null)
            return OBJECT_NONE;
        giveObject(map, target, group, true, index == 0 ? "self:objectOf(\"" + name + "\")"
                : "self:objectsOf(\"" + name + "\")[" + index + "]");
        return OBJECT_MADE;
    }

    private String nameOf(int symbol) {
        return service.symbolName(symbol);
    }

    // The table of an object, in units of the world (the box before its rotation, the points turned), read-only
    private void giveObject(TileMap map, MapObject object, EntityGroup group, boolean withProps, String what) {
        float ppu = map.pixelsPerUnit();
        float offsetX = group.offsetX();
        float offsetY = group.offsetY();
        IScriptRef values = props();
        try {
            prop(values, "id", INTEGER, object.id(), 0, null);
            prop(values, "name", TEXT, 0, 0, object.name());
            prop(values, "class", TEXT, 0, 0, object.className());
            prop(values, "shape", TEXT, 0, 0, object.shape().name().toLowerCase(Locale.ROOT));
            if (object.tileSet() != null)
                prop(values, "tile", INTEGER, object.tileId(), 0, null);
            prop(values, "x", FLOAT, 0, object.x() / ppu + offsetX, null);
            prop(values, "y", FLOAT, 0, object.y() / ppu + offsetY, null);
            prop(values, "width", FLOAT, 0, object.width() / ppu, null);
            prop(values, "height", FLOAT, 0, object.height() / ppu, null);
            prop(values, "rotation", FLOAT, 0, object.rotation(), null);
            givePoints(values, object, ppu, offsetX, offsetY, what);
            if (withProps) {
                IScriptRef nested = nested(values, "props", what + ".props");
                try {
                    ScriptComponent.Fill(this, nested, object.properties(), false, what + ".props");
                } finally {
                    nested.release();
                }
            }
            objectResultFunction.call().arg(values).invoke();
        } finally {
            values.release();
        }
    }

    // points (in the world) and localPoints (from the top left corner of the box, as in the file), lists of {x, y}
    // from 1: those of a polygon or a polyline, the position of a point, the four corners of any other box (clockwise
    // from the top left)
    private void givePoints(IScriptRef values, MapObject object, float ppu, float offsetX, float offsetY,
                            String what) {
        int count;
        float[] local;
        if (object.shape() == EMapObjectShape.POLYGON || object.shape() == EMapObjectShape.POLYLINE) {
            count = object.pointCount();
            local = new float[count * 2];
            for (int i = 0; i < count; ++i) {
                local[i * 2] = object.pointX(i);
                local[i * 2 + 1] = object.pointY(i);
            }
        } else if (object.shape() == EMapObjectShape.POINT) {
            count = 1;
            local = new float[2];
        } else {
            count = 4;
            local = new float[]{0, 0, object.width(), 0, object.width(), object.height(), 0, object.height()};
        }
        IScriptRef world = nested(values, "points", what + ".points");
        IScriptRef relative = nested(values, "localPoints", what + ".localPoints");
        float[] turned = new float[2];
        try {
            for (int i = 0; i < count; ++i) {
                MapObjectPoints.turned(object, object.x() + local[i * 2], object.y() + local[i * 2 + 1], ppu, offsetX,
                        offsetY, turned);
                givePoint(world, i + 1, turned[0], turned[1], what + ".points");
                givePoint(relative, i + 1, local[i * 2] / ppu, local[i * 2 + 1] / ppu, what + ".localPoints");
            }
        } finally {
            world.release();
            relative.release();
        }
    }

    private void givePoint(IScriptRef list, int index, float x, float y, String what) {
        IScriptRef point = nested(list, index, what + "[" + index + "]");
        try {
            prop(point, "x", FLOAT, 0, x, null);
            prop(point, "y", FLOAT, 0, y, null);
        } finally {
            point.release();
        }
    }

    private static void add(List<HostFunction> functions, String name, ScriptSignature signature,
                            IHostFunction body) {
        functions.add(new HostFunction("entity", name, signature, body, Identifier.ENGINE_NAMESPACE));
    }

    // An entity that sends a signal: in a world, and not in the init of its script
    private Entity signaling(IHostCall call) {
        Entity entity = entityOf(call);
        if (entity.world() == null)
            throw new ScriptException("the entity is in no world");
        if (entity.place() == Entity.PENDING_ADD)
            throw new ScriptException("not in its world yet (it enters at the end of this update)");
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

    private SavedValues saved(IHostCall call) {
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
            call.result((Boolean) value ? TRUE : FALSE);
            call.result(0L);
            call.result(0.0);
            call.result(null);
        } else if (value instanceof Integer || value instanceof Long) {
            // A Long: written by the code of the game, beyond what a script writes
            call.result(INTEGER);
            call.result(((Number) value).longValue());
            call.result(0.0);
            call.result(null);
        } else if (value instanceof Float) {
            call.result(FLOAT);
            call.result(0L);
            call.result(((Float) value).doubleValue());
            call.result(null);
        } else if (value instanceof String) {
            call.result(TEXT);
            call.result(0L);
            call.result(0.0);
            call.result((String) value);
        } else {
            call.result(NIL);
            call.result(0L);
            call.result(0.0);
            call.result(null);
        }
    }

    private static void savedSet(SavedValues state, String key, IHostCall call) {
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
