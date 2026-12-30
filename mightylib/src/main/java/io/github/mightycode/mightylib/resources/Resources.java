package io.github.mightycode.mightylib.resources;

import io.github.mightycode.mightylib.resources.internal.BatchResources;
import io.github.mightycode.mightylib.resources.internal.IGLElementSink;
import io.github.mightycode.mightylib.resources.internal.ResourcesAccess;
import io.github.mightycode.mightylib.resources.map.MapResourceProperties;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.sounds.ISoundBuffers;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;

import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;


/**
 * Registry and loading pipeline of the data read from the disk.
 *
 * <p>Single owner: references and states of the data are changed by the main thread only. Calls from other threads
 * (owned resources registered by a worker) are posted to the main thread. Workers only run the preload (initWithFile)
 * and, for THREAD_CONTEXT data, the load (internLoad), on a data that the main thread does not touch meanwhile.
 *
 * <p>Reconciliation: for each data, update compares what is wanted (referenced or not) with its state and starts the
 * next step. A data with a running step is never changed: when the step ends, update runs again, so a data unloaded
 * then loaded again while it was read ends in the wanted state without any special case.
 */
public final class Resources {
    public static final String DEFAULT_FOLDER = "resources/";

    // Reference added by loadAllOfType (AllResourcesMethod, batch descriptions)
    private static final String ALL_REFERENCE = "all";
    // Prefix of the references a data adds to its dependencies
    static final String DEPENDENCY_REFERENCE_PREFIX = "dependency:";
    // Reference of a batch loaded in advance (preloadBatch): its data are loaded after those wanted now
    static final String PRELOAD_REFERENCE_PREFIX = "preload:";
    // The reference a data adds to its loose dependencies (DataType.addLooseDependency)
    static final String LOOSE_REFERENCE_PREFIX = "loose:";
    // Name of the fallback of each type (ResourceLoader.createFallback), and the reference keeping it loaded
    public static final String FALLBACK_NAME = "error";

    /**
     * How the resources are loaded at the start of the engine: all of them, or by batch.
     */
    public static abstract class LoadingMethod{
        // Package-private: the hierarchy is closed, Resources knows only the methods below
        LoadingMethod() {}
    }
    /**
     * Every resource read at the start, and what the game draws sent to the card then: nothing is loaded while it is
     * played. For a small game; a larger one, which can't keep everything in memory, loads by batch
     * ({@link BatchResourcesMethod}).
     */
    public static final class AllResourcesMethod extends LoadingMethod{}
    /**
     * A first batch loaded at the start, the other batches when a scene asks for them.
     */
    public static final class BatchResourcesMethod extends LoadingMethod{
        private final String firstBatch;
        public BatchResourcesMethod(String firstBatch){
            this.firstBatch = firstBatch;
        }
    }

    // Fixed at the construction: the mandatory loaders, then those of the project, one per type of data
    private final List<ResourceLoader> loaders;
    private final ResourceSources sources;
    // The readers of the files by type and extension, read by the loaders on any thread
    private final ResourceReaders readers;

    // Read from any thread, written by the main thread (and by addOwnedResource, atomically)
    private final Map<Class<? extends DataType>, Map<String, DataType>> resources;
    // Told of each change of the registry (registryChanged)
    private final PathIndex pathIndex = new PathIndex();
    private final LoadingMethod loadingMethod;
    // Hot reload on file change: created off, started explicitly (code, command watch, system property)
    private final ResourceWatcher watcher = new ResourceWatcher(this);
    private final ResourceDescriber describer = new ResourceDescriber(this);
    private final BatchManager batches = new BatchManager(this);
    private final OwnerReferences owners = new OwnerReferences(this);
    private final FallbackRegistry fallbacks = new FallbackRegistry(this);
    private final ReloadManager reloads = new ReloadManager(this);
    private final DependencyGraph dependencies = new DependencyGraph(this);

    private final ResourceScheduler scheduler;
    private boolean shuttingDown;
    // A failure throws instead of using the fallback (EngineConfig.setStrictResources)
    // Volatile: written by the main thread at the setup, read by the loaders and the readers on any thread
    private volatile boolean strict;

    private volatile boolean initialized;
    private volatile boolean firstLoadDone;

    /**
     * The given loaders, in their order: those the plugins registered (EngineRegistry.resources), the mandatory ones of
     * the engine first. The list can't change afterward. The loaders read their files in the given stack of sources
     * (the engine's, the folder of the game, those of the plugins).
     */
    public Resources(LoadingMethod loadingMethod, int maxNumberOfWorkers, ResourceSources sources,
                     List<ResourceLoader> loaders) {
        this(loadingMethod, maxNumberOfWorkers, sources, loaders, ResourceReaders.of(LibraryLoaders.readers()));
    }

    /**
     * The given loaders, and the readers of the files by extension the loaders of some types choose from (those of
     * the plugins: Registrations.readers()).
     */
    public Resources(LoadingMethod loadingMethod, int maxNumberOfWorkers, ResourceSources sources,
                     List<ResourceLoader> loaders, ResourceReaders readers) {
        this.loadingMethod = loadingMethod;
        this.sources = Objects.requireNonNull(sources, "sources");
        this.readers = Objects.requireNonNull(readers, "readers");
        resources = new ConcurrentHashMap<>();
        this.loaders = checkedLoaders(loaders);

        scheduler = new ResourceScheduler(this, maxNumberOfWorkers);

        initialized = false;
        firstLoadDone = false;
    }

    // An unmodifiable copy; two loaders of the same type of data would share (and overwrite) one registry
    private static List<ResourceLoader> checkedLoaders(List<ResourceLoader> loaders) {
        Set<Class<? extends DataType>> types = new HashSet<>();
        for (ResourceLoader loader : loaders) {
            if (!types.add(loader.getType()))
                throw new IllegalArgumentException("Two loaders for the type " + loader.getType().getSimpleName()
                        + " (" + loader.getResourceNameType() + ")");
        }

        return List.copyOf(loaders);
    }

    // A type of data without loader: the loader to register (a plugin: registry.resources().add)
    static String NoLoaderMessage(Class<? extends DataType> type) {
        String loader = LibraryLoaders.loaderName(type);
        return "No loader for the type " + type.getSimpleName() + ": register "
                + (loader != null ? loader + " (or LibraryLoaders.all())" : "its loader")
                + " in IPlugin.register with registry.resources().add";
    }

    // The loaders, in their order (those of the plugins, the engine first); unmodifiable
    List<ResourceLoader> loaders() {
        return loaders;
    }

    /**
     * The readers of the files by type and extension ({@link IResourceReader}). Immutable and set by the constructor:
     * safe to read from any thread.
     */
    public ResourceReaders readers() {
        return readers;
    }

    /**
     * The stack of the sources of the files, from the lowest to the highest priority. Immutable and set by the
     * constructor: safe to read from any thread (workers, resource watcher).
     */
    public ResourceSources sources() {
        return sources;
    }

    public void setStrict(boolean strict) {
        this.strict = strict;
    }

    // Read by the loaders (collisions of names between sources), maybe on a worker: set before init
    boolean isStrict() {
        return strict;
    }

    // Where the batches hold the GL elements of their data (GLResources); null: nothing is sent to the card
    private IGLElementSink glElementSink;

    void setGLElementSink(IGLElementSink glElementSink) {
        this.glElementSink = glElementSink;
    }

    // The other packages of the engine reach them through ResourcesAccess
    static {
        ResourcesAccess.setResources(new Access());
    }

    private static final class Access implements ResourcesAccess.IResourcesAccess {
        @Override
        public List<ResourceLoader> loaders(Resources resources) { return resources.loaders(); }

        @Override
        public void setGLElementSink(Resources resources, IGLElementSink sink) { resources.setGLElementSink(sink); }

        @Override
        public <T extends DataType> List<T> loadBeforeInit(Resources resources, Class<T> type, List<String> names,
                                                           String owner) {
            return resources.loadBeforeInit(type, names, owner);
        }

        @Override
        public boolean isReady(Resources resources, DataType data, String owner) {
            return resources.owners.isReady(owner, data);
        }

        @Override
        public boolean isAwaited(DataType data) {
            if (data.isLoaded() || data.failed)
                return false;

            Resources resources = data.managedBy();
            if (resources != null && !data.isReferenced())
                resources.reportUnheld(data);
            return true;
        }
    }

    // The data already reported by reportUnheld
    private final Set<String> reportedUnheld = new HashSet<>();

    private void reportUnheld(DataType data) {
        String name = data.getClass().getSimpleName() + " " + data.getDataName();
        if (reportedUnheld.add(name))
            Logger.Warn(Logger.CATEGORY_RESOURCES, name + " is drawn but nothing loads it, so it does not appear: list "
                    + "it in a batch of the scene, or hold it by Resources.reference");
    }

    IGLElementSink glElementSink() {
        return glElementSink;
    }

    // The properties of the map objects that name a resource (EngineRegistry.mapResources), given by the engine
    private volatile MapResourceProperties mapResourceProperties = MapResourceProperties.NONE;

    /** The properties of the map objects whose text names a resource: the readers of the maps declare them. */
    public void setMapResourceProperties(MapResourceProperties properties) {
        mapResourceProperties = Objects.requireNonNull(properties, "properties");
    }

    /** The properties of the map objects whose text names a resource; none by default. Any thread. */
    public MapResourceProperties mapResourceProperties() {
        return mapResourceProperties;
    }

    // Where the sounds keep their samples: the sound service, given by the engine; none in tests
    private ISoundBuffers soundBuffers;

    public void setSoundBuffers(ISoundBuffers soundBuffers) {
        this.soundBuffers = soundBuffers;
    }

    // Null without sound service
    public ISoundBuffers soundBuffers() {
        return soundBuffers;
    }

    public static final float DEFAULT_SOUND_STREAM_SECONDS = 10;

    // Read by the workers, set before the first loading
    private volatile float soundStreamSeconds = DEFAULT_SOUND_STREAM_SECONDS;

    /** From this duration, in seconds, the sounds are decoded while they play; for those read from now on. */
    public void setSoundStreamSeconds(float seconds) {
        soundStreamSeconds = seconds;
    }

    public float soundStreamSeconds() { return soundStreamSeconds; }

    // Reloads reading their new version at the same time (both versions stay in memory); the others wait
    public void setMaxReloadCopies(int maxReloadCopies) {
        reloads.setMaxCopies(maxReloadCopies);
    }

    // True once init created the data of every loader (getResource needs it)
    public boolean isInitialized() {
        return initialized;
    }

    public void init() {
        if (initialized)
            return;

        // Init all loaders
        for (ResourceLoader loader : loaders)
            register(loader);

        initialized = true;
    }

    // The data of this loader enter the registry, once (loadBeforeInit can do it before init)
    private void register(ResourceLoader loader) {
        if (resources.containsKey(loader.getType()))
            return;

        loader.attachTo(this);
        Map<String, DataType> map = new ConcurrentHashMap<>();
        loader.create(map);
        for (DataType data : map.values())
            data.attachTo(this);
        resources.put(loader.getType(), map);
        fallbacks.register(loader, map);
    }

    /**
     * Main thread, before init: registers this type alone, then loads those of these data that exist, held by the
     * owner, and waits for them. What the engine shows before its first load (the icon of its window): the type must
     * depend on no other one. An unknown name is left out, the caller reports it; a data that failed is reported and
     * returned not loaded.
     */
    <T extends DataType> List<T> loadBeforeInit(Class<T> type, List<String> names, String owner) {
        if (initialized)
            throw new IllegalStateException("The resources are already initialized");

        ResourceLoader loader = getLoader(type);
        if (loader == null)
            throw new IllegalStateException(NoLoaderMessage(type));
        register(loader);

        List<T> found = new ArrayList<>();
        for (String name : names) {
            if (!isExistingResource(type, name))
                continue;
            reference(type, name, owner);
            found.add(getResource(type, name));
        }
        notCancellable(this::finishSteps);
        return found;
    }

    // ---- Fallbacks (see FallbackRegistry) ----

    void loadFallbacks() {
        fallbacks.loadAll();
    }

    public <T extends DataType> T getFallback(Class<T> type) {
        return fallbacks.get(type);
    }

    boolean hasFallback(DataType data) {
        return fallbacks.has(data);
    }

    public boolean isFallback(DataType data) {
        return fallbacks.is(data);
    }

    public <T extends DataType> T usable(Class<T> type, T data) {
        return fallbacks.usable(type, data);
    }

    // getResource, with the fallback of the type for an unknown name (reported once per name)
    public <T extends DataType> T getResourceOrFallback(Class<T> type, String name) {
        T data = getResource(type, name);
        if (data != null)
            return data;

        return fallbacks.forUnknown(type, name, strict);
    }


    /**
     * Loads synchronously the first batch (or every resource without batches), on the main thread, once. Not
     * cancellable: an interruption of the thread, before or during the load, does not stop it, and the interrupted
     * status is set again when the load ends.
     */
    public void load() {
        if (firstLoadDone)
            return;

        // Not cancellable: an incomplete first load leaves the game without its resources
        notCancellable(this::loadFirst);
    }

    // Runs a loading that returns whether the thread was interrupted during it. The interruption is noted and cleared,
    // else each sleep of the wait would throw at once, then set again at the end
    private static void notCancellable(BooleanSupplier loading) {
        boolean interrupted = Thread.interrupted();
        try {
            interrupted |= loading.getAsBoolean();
        } finally {
            if (interrupted)
                Thread.currentThread().interrupt();
        }
    }

    // The first load to its end; returns whether the thread was interrupted during it
    private boolean loadFirst() {
        // Fallbacks first: they replace the data still loading
        loadFallbacks();

        Logger.Info(Logger.CATEGORY_RESOURCES, "Load Resources");
        if (loadingMethod instanceof BatchResourcesMethod){
            // The batch descriptions first: they are loaded immediately
            loadAllOfType(BatchResources.class);
            loadEngineBatch();
            loadBatch(((BatchResourcesMethod) loadingMethod).firstBatch);
        } else {
            for (ResourceLoader loader : loaders){
                loadAllOfType(loader.getType());
            }
            // Everything is loaded already: the batch keeps its reference, as with the batch method
            loadEngineBatch();
        }

        boolean interrupted = finishSteps();
        finishLoading();
        return interrupted;
    }

    // Main context steps may depend on worker results, so keep processing until everything is done. Returns whether the
    // thread was interrupted meanwhile
    private boolean finishSteps() {
        boolean interrupted = false;
        while (true) {
            scheduler.process(-1);
            if (finishedCurrentLoading())
                break;

            try {
                // Synchronous first load: the main thread runs the steps the workers give back, at most 1 ms late
                //noinspection BusyWait
                Thread.sleep(1);
            } catch (InterruptedException e) {
                // Noted, set again by load once everything is loaded
                interrupted = true;
            }
        }
        return interrupted;
    }


    // The resources of the engine (EngineResources.ENGINE_BATCH), before the first batch of the game, never unloaded
    private void loadEngineBatch() {
        // Without batch descriptions (no BatchLoader), there is no batch to load
        if (!resources.containsKey(BatchResources.class))
            return;

        if (!isExistingResource(BatchResources.class, EngineResources.ENGINE_BATCH)) {
            // The source of the engine is missing or incomplete (folder of development, replaced classpath)
            String message = "the batch of the engine " + EngineResources.ENGINE_BATCH + " is in no source ("
                    + sources + ")";
            if (strict)
                throw new IllegalStateException("Strict resources: " + message);

            Logger.Warn(Logger.CATEGORY_RESOURCES, message + ", the shaders and fonts of the engine are not loaded");
            return;
        }

        batches.load(EngineResources.ENGINE_BATCH);
    }

    private void finishLoading() {
        if (glElementSink != null)
            glElementSink.fallbackDataLoaded(fallbacks.all());
        // Held for good, as the data are; the loading screen of the first scene waits for it
        if (loadingMethod instanceof AllResourcesMethod)
            GLElementHold.ofTheGame(this);
        firstLoadDone = true;
    }

    /**
     * Main thread: apply the results of the workers, update the data and run the main context steps
     * until the time is spent (at least one step), or until nothing is left with -1.
     */
    public void process(int allowedMilliseconds) {
        if (!initialized)
            throw new RuntimeException("Resources not initialized");

        scheduler.process(allowedMilliseconds);
    }

    // Main thread: same, until the deadline (System.nanoTime), at least one step. Called by MainLoop with the frame budget.
    public void processUntil(long deadlineNanos) {
        if (!initialized)
            throw new RuntimeException("Resources not initialized");

        scheduler.processUntil(deadlineNanos);
    }

    // Main thread: true when no data is being loaded or unloaded
    public boolean finishedCurrentLoading() {
        // What is only preloaded does not count: a loading screen does not wait for the next scene
        return scheduler.isIdle() && dependencies.waitingUrgentCount() == 0;
    }

    // Main thread: see ResourceDescriber
    public JSONObject describe() {
        return describer.describe();
    }

    public JSONObject describe(ResourceSelection selection) {
        return describer.describe(selection);
    }

    // The stack of the sources; with a path (null: none), the sources that have it and the one that serves it
    public JSONObject describeSources(String path) {
        return ResourceDescriber.DescribeSources(sources, path);
    }

    JSONObject describePipeline() {
        JSONObject pipeline = new JSONObject();
        scheduler.describe(pipeline);
        pipeline.put("waitingDependencies", dependencies.waitingCount());
        pipeline.put("finished", finishedCurrentLoading());
        int[] progress = wantedProgress();
        pipeline.put("wantedDone", progress[0]);
        pipeline.put("wantedTotal", progress[1]);
        return pipeline;
    }

    Map<Class<? extends DataType>, Map<String, DataType>> registry() {
        return resources;
    }

    // Names of the declared data of a type (loaded or not), empty for an unknown type
    public List<String> getResourceNames(Class<? extends DataType> type) {
        Map<String, DataType> ofType = resources.get(type);
        return ofType == null ? new ArrayList<>() : new ArrayList<>(ofType.keySet());
    }

    // ---- Reconciliation, main thread only ----

    void runOnMainThread(Runnable task) {
        scheduler.runOnMainThread(task);
    }

    BatchManager batches() {
        return batches;
    }

    DependencyGraph dependencies() {
        return dependencies;
    }

    void enqueueUpdate(DataType data) {
        scheduler.enqueueUpdate(data);
    }

    void requestUpdate(DataType data) {
        // Immediate data are set up in the call that wants them (batch descriptions are read right after)
        if (data.getTypeSetUp() == DataType.TYPE_SET_UP.IMMEDIATELY_IN_CURRENT_CONTEXT)
            update(data);
        else
            scheduler.enqueueUpdate(data);
    }

    boolean isWanted(DataType data) {
        // A reload copy is wanted while it is the current copy of a wanted data
        if (data.reloadOf != null)
            return data.reloadOf.reloadCopy == data && isWanted(data.reloadOf);

        // The references of other data alone keep nothing: one of them must come from a data wanted otherwise
        return !shuttingDown && !data.deleteWanted && data.isReferenced() && dependencies.isRooted(data);
    }

    void update(DataType data) {
        if (data.jobRunning) {
            // The running step is useless: the loader may stop it (DataType.checkCancelled)
            if (!isWanted(data) || data.reloadWanted)
                data.setCancelled(true);
            return;
        }

        if (!isWanted(data)) {
            if (shuttingDown) {
                unload(data);
            } else {
                for (DataType member : dependencies.unloadedTogether(data))
                    unload(member);
            }
            return;
        }

        if (data.reloadWanted) {
            // Too many copies alive: waits for a place (still loaded and usable)
            if (data.isLoaded() && data.reloadOf == null && reloads.mustWait(data))
                return;

            data.reloadWanted = false;

            // Loaded: the new version is read apart, the data stays usable meanwhile
            if (data.isLoaded() && data.reloadOf == null && reloads.startCopy(data))
                return;

            data.failed = false;
            data.failureSources = List.of();
            dependencies.stopWaiting(data);
            dependencies.release(data);
            data.discard();
            reloads.wakeDeferred();
        }

        if (data.failed || data.isLoaded())
            return;

        if (!data.isPreLoaded()) {
            startStep(data, true);
            return;
        }

        dependencies.acquire(data);
        // Immediate data in a cycle: the update of a dependency came back to this one, and went further
        if (!data.isPreLoaded() || data.jobRunning || data.isLoaded())
            return;

        for (DataType dependency : data.getDependencies()) {
            // A failed dependency with a fallback is replaced by it (Resources.usable): the data can be loaded
            if (dependency.failed && !hasFallback(dependency)) {
                fail(data, "its dependency " + dependency.getClass().getSimpleName() + " "
                        + dependency.getDataName() + " failed");
                return;
            }
        }

        if (!dependencies.allReady(data)) {
            String cycle = DependencyGraph.findCycle(data);
            if (cycle != null) {
                fail(data, "dependency cycle (" + cycle + ")");
                return;
            }

            dependencies.waitFor(data);
        } else {
            dependencies.stopWaiting(data);
            startStep(data, false);
        }
    }

    // No longer wanted, and no step of it runs: back to the initial state, its dependencies released
    private void unload(DataType data) {
        dependencies.stopWaiting(data);
        dependencies.release(data);
        data.failed = false;
        data.failureSources = List.of();
        data.reloadWanted = false;
        data.urgent = false;
        data.discard();
        if (!shuttingDown)
            GLElementHold.changed(data);
        // Waited for as a member of a loose closure: never loaded now, what waited looks again
        dependencies.wakeLooseWaiters(data);

        // The new version being read is not needed either
        DataType copy = data.reloadCopy;
        if (copy != null) {
            data.reloadCopy = null;
            update(copy);
            reloads.copyEnded();
        }
        reloads.forget(data);

        if (data.deleteWanted) {
            Map<String, DataType> map = resources.get(data.getClass());
            if (map != null && map.remove(data.getDataName(), data))
                pathIndex.registryChanged(data.getClass());
        }
    }

    /**
     * The data cannot be loaded: back to the initial state (its dependencies released) until it is no longer wanted
     * or reloaded; the data waiting for it fail too, instead of waiting forever.
     */
    private void fail(DataType data, String reason) {
        String message = data.getClass().getSimpleName() + " " + data.getDataName() + " failed: " + reason;
        // A fallback must never fail: nothing could replace it
        if (data.reloadOf != null && !isWanted(data)) {
            reloads.fail(data, message);
            return;
        }

        if (strict || isFallback(data))
            throw new IllegalStateException((strict ? "Strict resources: " : "Fallback failed: ") + message);

        if (data.reloadOf != null) {
            reloads.fail(data, message);
            return;
        }

        boolean replaced = hasFallback(data);
        Logger.Warn(Logger.CATEGORY_RESOURCES, message + (replaced ? ", its fallback is used" : ""));

        data.failed = true;
        data.failureSources = dependencies.failureSources(data);
        dependencies.stopWaiting(data);
        dependencies.release(data);
        data.discard();
        // What it would have drawn no longer holds a loading screen
        GLElementHold.changed(data);
        dependencies.wakeLooseWaiters(data);

        List<DataType> waiters = new ArrayList<>(data.waiters);
        data.waiters.clear();
        for (DataType waiter : waiters) {
            if (!waiter.waitingDependencies || waiter.failed)
                continue;

            // Replaced by the fallback: the waiters go on with it
            if (replaced)
                scheduler.enqueueUpdate(waiter);
            else
                fail(waiter, "its dependency " + data.getClass().getSimpleName() + " " + data.getDataName() + " failed");
        }
    }

    // Preload (read the file) or load (compute) the data, where its type wants it
    private void startStep(DataType data, boolean preload) {
        ResourceLoader loader = null;
        if (preload) {
            loader = findLoader(data);
            if (loader == null) {
                fail(data, "no loader");
                return;
            }
            // Read again from the start (after an unload or a failure): the read declares its dependencies again,
            // a require or a spawn removed from the file is no longer one (released already: acquiredDependencies)
            data.getDependencies().clear();
            data.getLooseDependencies().clear();
        }

        data.jobRunning = true;
        data.setCancelled(false);
        StepResult result = new StepResult();
        ResourceLoader stepLoader = loader;

        Runnable work = () -> {
            try {
                if (preload) {
                    data.beginRead();
                    stepLoader.read(data);
                } else {
                    result.success = data.runLoad();
                }
            } catch (Throwable e) {
                result.error = e;
            }
        };

        Runnable end = () -> endStep(data, preload, result);

        scheduler.submit(data, preload, work, end);
    }

    private static class StepResult {
        boolean success = true;
        Throwable error;
    }

    private void endStep(DataType data, boolean preload, StepResult result) {
        data.jobRunning = false;

        if (result.error instanceof CancellationException) {
            // Stopped by the loader: nothing to keep of a read, update discards the data or starts it again
            if (preload)
                data.discard();
            scheduler.stepCancelled();
        } else if (result.error instanceof ResourceException) {
            // Expected (the data is wrong, not the code): one line, no stack trace
            fail(data, result.error.getMessage());
        } else if (result.error != null) {
            Logger.LogException("Unexpected error while loading " + data.getDataName(), result.error);
            fail(data, (preload ? "preload" : "load") + " threw " + result.error);
        } else if (preload) {
            data.setPreloaded();
            GLElementHold.changed(data);
        } else if (result.success) {
            DataType loaded = data.reloadOf != null && isWanted(data) ? data.reloadOf : data;
            if (loaded != data) {
                reloads.commit(data);
            } else {
                data.loadDone(true);
                dependencies.wakeWaiters(data);
                reloads.contentChanged(data);
            }

            // Not the first version: the GL elements that failed with a previous one are tried again
            if (glElementSink != null && loaded.getVersion() > 1)
                glElementSink.dataReloaded(loaded);
        } else {
            fail(data, "load returned false");
        }

        stepEnded(data);
    }

    // The step of the data ended, or was skipped
    void stepEnded(DataType data) {
        dependencies.wakePutOff();
        // Wanted state may have changed meanwhile: unloaded if no longer referenced, next step otherwise
        requestUpdate(data);
    }

    // Loader of the type of the data, or of one of its parent types
    private ResourceLoader findLoader(DataType data) {
        ResourceLoader loader = getLoader(data.getClass());
        if (loader != null)
            return loader;

        for (ResourceLoader candidate : loaders) {
            if (candidate.getType().isInstance(data))
                return candidate;
        }

        return null;
    }

    void addReferenceAndUpdate(DataType data, String reference) {
        data.addReference(reference);
        // A dependency reference is urgent as its dependent is (DependencyGraph.acquire)
        if (!reference.startsWith(PRELOAD_REFERENCE_PREFIX) && !reference.startsWith(DEPENDENCY_REFERENCE_PREFIX)
                && !reference.startsWith(LOOSE_REFERENCE_PREFIX))
            makeUrgent(data);

        dependencies.wakePutOff();
        requestUpdate(data);
    }

    // True when the steps of the data go before the preload ones: wanted now, or not wanted anymore (skipped quickly)
    boolean isUrgent(DataType data) {
        DataType original = data.reloadOf != null ? data.reloadOf : data;
        return data.urgent || original.urgent || !isWanted(data);
    }

    // The data and what it depends on are wanted now: their queued steps are promoted, the next ones go first
    void makeUrgent(DataType data) {
        if (data.urgent)
            return;

        data.urgent = true;
        scheduler.promote(data);
        for (DataType dependency : data.getDependencies())
            makeUrgent(dependency);
        for (DataType dependency : data.getLooseDependencies())
            makeUrgent(dependency);
    }

    void removeReferenceAndUpdate(DataType data, String reference) {
        data.removeReference(reference);
        requestUpdate(data);
    }

    // ---- Registry ----

    public Class<? extends DataType> getClassFromName(String name) {
        for (ResourceLoader resourceLoader : loaders) {
            if (resourceLoader.getResourceNameType().equals(name))
                return resourceLoader.getType();
        }

        return null;
    }

    public <T extends DataType> T getResource(Class<T> type, String name) {
        if (!resources.containsKey(type)) {
            throw new IllegalStateException(NoLoaderMessage(type));
        }

        return type.cast(resources.get(type).get(name));
    }

    private ResourceLoader getLoader (Class<? extends DataType> typeOfResource){
        for (ResourceLoader loader : loaders){
            if (typeOfResource.equals(loader.getType()))
                return loader;
        }

        return null;
    }

    public boolean isExistingResource(Class<? extends DataType> type, String name) {
        if (!resources.containsKey(type))
            return false;

        return resources.get(type).containsKey(name);
    }

    /**
     * The registered data of this type read from this file (a logical path among its sourcePaths), null if none.
     * The name stays the key of the registry: a file hidden by another of the same name has no data. Any thread.
     * @throws IllegalStateException if no loader serves this type
     * @throws IllegalArgumentException if the path is absolute or contains ".."
     */
    public <T extends DataType> T getResourceByPath(Class<T> type, String path) {
        Map<String, DataType> ofType = resources.get(type);
        if (ofType == null)
            throw new IllegalStateException(NoLoaderMessage(type));

        return type.cast(pathIndex.find(type, ofType, ResourceSources.normalize(path)));
    }

    /**
     * The data of this type that a file references by a path relative to it (ResourceSources.relativeTo), for the
     * loaders that read references between files. Any thread.
     * @param file the logical path of the file that writes the reference
     * @throws ResourceException naming the file and the reference: path absolute or out of the sources, no file
     *                           there, a file of another type, or a file hidden by another of the same name
     */
    public <T extends DataType> T resolveResource(Class<T> type, String file, String reference) {
        String logical;
        try {
            logical = ResourceSources.relativeTo(file, reference);
        } catch (IllegalArgumentException e) {
            throw new ResourceException(file + ": " + e.getMessage());
        }

        T data = getResourceByPath(type, logical);
        if (data != null)
            return data;

        String referenced = file + ": " + reference + " (" + logical + ")";
        if (!sources.exists(logical) || sources.isFolder(logical))
            throw new ResourceException(referenced + " is not in the sources");

        ResourceLoader loader = getLoader(type);
        String name = loader == null ? null : loader.filterFile(logical);
        if (name == null)
            throw new ResourceException(referenced + " is not a " + typeName(type) + " file");

        DataType sameName = resources.get(type).get(name);
        if (sameName != null)
            throw new ResourceException(referenced + " is hidden by " + String.join(", ", sameName.sourcePaths())
                    + ", the " + typeName(type) + " of the same name " + name + ": rename one of them");

        throw new ResourceException(referenced + " has no " + typeName(type));
    }

    private String typeName(Class<? extends DataType> type) {
        ResourceLoader loader = getLoader(type);
        return loader == null ? type.getSimpleName() : loader.getResourceNameType();
    }

    // ---- Batches (see BatchManager) ----

    // With AllResourcesMethod everything is loaded at the start: the batches of a scene (Scene.getInvolvedBatch) have
    // nothing to do, so that the same scene runs with both methods
    private boolean ignoresBatches(String action, String batchName) {
        if (loadingMethod instanceof BatchResourcesMethod)
            return false;
        if (Logger.isEnabled(ELogLevel.DEBUG, Logger.CATEGORY_RESOURCES))
            Logger.Debug(Logger.CATEGORY_RESOURCES, action + " batch " + batchName
                    + " ignored: every resource is loaded (AllResourcesMethod)");
        return true;
    }

    /**
     * Loads the data of a batch and keeps them until {@link #unloadBatch}. Does nothing with
     * {@link AllResourcesMethod}: everything is loaded already.
     */
    public void loadBatch(String batchName) {
        if (ignoresBatches("Load", batchName))
            return;

        batches.load(batchName);
    }

    /**
     * Whether nothing of a batch asked by {@link #loadBatch} is still loading, whatever else is: its data and what they
     * depend on are read, and what they draw is on the graphics card. A resource that failed counts as ready: its
     * fallback is shown. False for a batch that is not loaded, or only preloaded; always true with
     * {@link AllResourcesMethod} once the first loading is over. Main thread.
     */
    public boolean isBatchReady(String batchName) {
        if (!(loadingMethod instanceof BatchResourcesMethod))
            return firstLoadDone;

        return batches.isReady(batchName);
    }

    /**
     * Load a batch in advance (the next scene): its data are read and loaded after everything wanted now, and a
     * loading screen does not wait for them. Loading the batch for real (loadBatch) makes them urgent, and costs
     * nothing for what is already loaded. Cancel with cancelPreloadBatch once the batch is loaded or no longer wanted.
     * Does nothing with {@link AllResourcesMethod}.
     */
    public void preloadBatch(String batchName) {
        if (ignoresBatches("Preload", batchName))
            return;

        batches.preload(batchName);
    }

    // Release the reference of one preloadBatch: what nothing else wants is unloaded
    public void cancelPreloadBatch(String batchName) {
        if (!(loadingMethod instanceof BatchResourcesMethod))
            return;

        batches.cancelPreload(batchName);
    }

    // What a batch loads: data by type, loaded ones, estimated memory (see BatchManager.preview)
    public JSONObject describeBatch(String batchName) {
        return batches.preview(batchName);
    }

    /**
     * Releases what {@link #loadBatch} keeps: what nothing else wants is unloaded. Does nothing with
     * {@link AllResourcesMethod}.
     */
    public void unloadBatch(String batchName) {
        if (ignoresBatches("Unload", batchName))
            return;

        batches.unload(batchName);
    }

    // ---- Data held one by one by an owner (see OwnerReferences) ----

    /**
     * The owner wants this data now: it is loaded with what it depends on, the GL elements of what it draws
     * sent during the loading (a loading screen waits for them), and kept until release or releaseAll by the same
     * owner. Taking it twice holds it once. An unknown name is an error, and nothing is held. Posted to the main thread
     * from another thread.
     * @param owner any name (a scene, a system), distinct from the other owners
     */
    public void reference(Class<? extends DataType> type, String name, String owner) {
        runOnMainThread(() -> owners.hold(type, name, owner, true));
    }

    /**
     * The owner will want this data soon: it is loaded after everything wanted now (like preloadBatch), and kept
     * until release or releaseAll by the same owner. Held beside a reference of the same owner: both are kept. Posted
     * to the main thread from another thread.
     */
    public void preload(Class<? extends DataType> type, String name, String owner) {
        runOnMainThread(() -> owners.hold(type, name, owner, false));
    }

    /**
     * Releases what the owner holds on this data, its reference and its preload: a data nothing else wants is
     * unloaded. Nothing if the owner does not hold it. Posted to the main thread from another thread.
     */
    public void release(Class<? extends DataType> type, String name, String owner) {
        runOnMainThread(() -> owners.release(type, name, owner));
    }

    /**
     * Releases every data the owner holds (the unload of a scene): those nothing else wants are unloaded. Posted to
     * the main thread from another thread.
     */
    public void releaseAll(String owner) {
        runOnMainThread(() -> owners.releaseAll(owner));
    }

    // Main thread: the names of the data of this type the owner holds now (reference) or in advance (preload)
    List<String> heldBy(String owner, Class<? extends DataType> type, boolean now) {
        return owners.held(owner, type, now);
    }

    // ---- Whole types ----

    void loadAllOfType(Class<? extends DataType> typeOfResource){
        runOnMainThread(() -> {
            for (DataType dataType : resources.get(typeOfResource).values()) {
                if (!dataType.references.contains(ALL_REFERENCE))
                    addReferenceAndUpdate(dataType, ALL_REFERENCE);
            }
        });
    }

    public void reloadAllOfType() {
        for (Class<? extends DataType> c : resources.keySet()) {
            reloadAllOfType(c);
        }
    }

    /**
     * Read again the loaded (or failed) data matching the selection, see reload(DataType).
     *
     * @return the number of data concerned (0 is not an error)
     */
    public int reload(ResourceSelection selection) {
        List<DataType> selected = new ArrayList<>();
        forEachRegistered((type, data) -> {
            if ((data.isLoaded() || data.hasFailed() || data.jobRunning) && isReloadable(data)
                    && selection.matches(type, data))
                selected.add(data);
        });

        runOnMainThread(() -> {
            for (DataType data : selected)
                reloads.request(data);
        });
        return selected.size();
    }

    // Read again from the disk the loaded data of this type
    public void reloadAllOfType(Class<? extends DataType> typeOfResource) {
        runOnMainThread(() -> {
            for (DataType dataType : resources.get(typeOfResource).values())
                reloads.request(dataType);
        });
    }

    /**
     * Read again one data from its source. A loaded data stays usable with its previous version until the new one
     * is loaded (or kept if it fails); then the data using it are read again. A failed data is read again in place.
     */
    public void reload(DataType dataType) {
        runOnMainThread(() -> reloads.request(dataType));
    }

    // Off until asked: watcher().watchAll(), watcher().watch(ResourceSelection...), command watch
    public ResourceWatcher watcher() {
        return watcher;
    }

    /**
     * Any thread (the resource watcher): looks for the files created since the start, and registers the data of those
     * the filter accepts, so they can be loaded by name or by a batch pattern. Existing data are left untouched.
     */
    void discoverNewFiles(java.util.function.BiPredicate<Class<? extends DataType>, DataType> accepted) {
        Map<Class<? extends DataType>, Map<String, DataType>> found = new LinkedHashMap<>();
        for (ResourceLoader loader : loaders) {
            Map<String, DataType> map = new HashMap<>();
            try {
                loader.discover(map);
            } catch (RuntimeException e) {
                Logger.Warn(Logger.CATEGORY_RESOURCES, "Watch: can't look for new " + loader.getResourceNameType() + " files: "
                        + e.getMessage());
                continue;
            }
            found.put(loader.getType(), map);
        }

        runOnMainThread(() -> {
            int added = 0;
            for (Map.Entry<Class<? extends DataType>, Map<String, DataType>> ofType : found.entrySet()) {
                Map<String, DataType> registered = resources.get(ofType.getKey());
                if (registered == null)
                    continue;

                for (Map.Entry<String, DataType> entry : ofType.getValue().entrySet()) {
                    if (registered.containsKey(entry.getKey()) || !accepted.test(ofType.getKey(), entry.getValue()))
                        continue;

                    entry.getValue().attachTo(this);
                    registered.put(entry.getKey(), entry.getValue());
                    pathIndex.registryChanged(ofType.getKey());
                    ++added;
                    Logger.Info(Logger.CATEGORY_RESOURCES, "Watch: new " + ofType.getKey().getSimpleName() + " " + entry.getKey());
                }
            }

            // A batch described by a pattern may list the new data
            if (added > 0)
                batches.refreshLoaded();
        });
    }

    // Any thread: every registered data with its registered type (weakly consistent snapshot)
    void forEachRegistered(java.util.function.BiConsumer<Class<? extends DataType>, DataType> action) {
        for (Map.Entry<Class<? extends DataType>, Map<String, DataType>> ofType : resources.entrySet()) {
            for (DataType data : ofType.getValue().values())
                action.accept(ofType.getKey(), data);
        }
    }

    /**
     * Main thread: {done, total} of the data wanted now (not the preloaded ones, the placeholders nor the reload
     * copies); a failed data counts as done (its fallback is used). For a loading screen: show done - done at the
     * start of the loading over total - done at the start. The total grows when a data read adds dependencies.
     */
    public int[] wantedProgress() {
        int[] progress = new int[2];
        forEachRegistered((type, data) -> {
            if (!isWanted(data) || !isUrgent(data) || isFallback(data))
                return;

            ++progress[1];
            if (data.isLoaded() || data.hasFailed())
                ++progress[0];
        });

        return progress;
    }

    // Data that reload can read again from a file (not generated by the code, not a placeholder)
    boolean isReloadable(DataType data) {
        return !data.preloadedByCode && data.hasSource() && !isFallback(data);
    }

    // At the exit: unload everything not being read, whatever its references
    public void unload(){
        watcher.stop();
        Logger.Info(Logger.CATEGORY_RESOURCES, "Unload Resources");
        runOnMainThread(() -> {
            shuttingDown = true;
            for (Map<String, DataType> ofType : resources.values()) {
                for (DataType dataType : ofType.values())
                    update(dataType);
            }
        });
    }

    // ---- Data added by the code ----

    // Data created by the code, read by its loader then loaded; referenced as "manually"
    public void addResourceAndSetUp(Class<? extends DataType> type, DataType dataType) {
        runOnMainThread(() -> {
            dataType.attachTo(this);
            resources.get(type).put(dataType.getDataName(), dataType);
            pathIndex.registryChanged(type);
            addReferenceAndUpdate(dataType, "manually");
        });
    }

    // Data created and preloaded (setPreloaded) by the code, then loaded; referenced as "manually"
    public void addPreLoadedResource(DataType dataType) {
        runOnMainThread(() -> {
            dataType.preloadedByCode = true;
            dataType.attachTo(this);
            resources.get(dataType.getClass()).put(dataType.getDataName(), dataType);
            pathIndex.registryChanged(dataType.getClass());
            addReferenceAndUpdate(dataType, "manually");
        });
    }

    /**
     * Register a resource owned by another one (textures of a model...), callable from a worker thread.
     * If a resource with the same name already exists it is shared and returned instead of the given one.
     * The owner adds a reference and must call releaseOwnedResource with the same owner name.
     */
    public <T extends DataType> T addOwnedResource(Class<T> type, T dataType, String owner) {
        // Attached before being visible to other threads; a data given while another one is shared is dropped
        dataType.attachTo(this);
        DataType registered = resources.get(type).putIfAbsent(dataType.getDataName(), dataType);
        if (registered == null) {
            pathIndex.registryChanged(type);
            registered = dataType;
            registered.setNotManuallyCreated();
        }

        DataType shared = registered;
        runOnMainThread(() -> addReferenceAndUpdate(shared, owner));

        return type.cast(registered);
    }

    // Remove the reference added by addOwnedResource, the resource is unloaded when nothing uses it anymore
    public void releaseOwnedResource(DataType dataType, String owner) {
        runOnMainThread(() -> removeReferenceAndUpdate(dataType, owner));
    }

    // Unload then remove a data created by the code
    public void deleteResource(Class<? extends DataType> type, String name) {
        DataType dataType = resources.get(type).get(name);
        deleteResource(dataType);
    }

    public void deleteResource(DataType dataType) {
        if (dataType == null)
            return;

        if (!dataType.isManuallyCreated())
            throw new RuntimeException("Can't delete resource: " + dataType.getDataName() + " because it's not manually created");

        runOnMainThread(() -> {
            dataType.deleteWanted = true;
            update(dataType);
        });
    }
}
