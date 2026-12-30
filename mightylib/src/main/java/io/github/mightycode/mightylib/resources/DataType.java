package io.github.mightycode.mightylib.resources;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.graphics.GLElement;
import io.github.mightycode.mightylib.utils.LoadingElement;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.UUID;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Data read from the disk (preload) then computed (load), managed by Resources.
 * States and references are changed by the main thread only (Resources is their single owner);
 * workers only run initWithFile and internLoad on a data that Resources does not touch meanwhile.
 * A new type extends SingleSourceDataType (one file), MultiSourceDataType (several files) or this class (no file),
 * with its ResourceLoader. Hooks: internLoad, internUnload, internCancelPreload, the GL element (glElementType,
 * glElementName, createGLElement, drawsDependency), the memory estimates and the hot reload (createReloadCopy,
 * swapContent, reloadFailed). The other methods are final.
 */
public abstract class DataType extends UUID implements LoadingElement {

    private final String dataName;

    // The Resources managing this data, set when it registers it (see attachTo); null before.
    // Volatile: owned resources are registered by worker threads
    private volatile Resources owner;

    // Volatile: written by the main thread, read by any thread
    // Step where data are read from disk and dependencies are listed
    private volatile boolean correctlyPreLoaded;

    // From the first line of a read until the content is discarded: a read that failed or stopped may have kept some
    private volatile boolean readBegun;

    // When dependencies are loaded, this data can be loaded and well computed
    private volatile boolean correctlyLoaded;

    // Names of what uses this data (batches, "manually"...), the same name can appear several times
    // Read by Resources and ResourceDescriber (package)
    final List<String> references;

    // Filled while preloading in a worker thread, read from the main thread
    private final CopyOnWriteArrayList<DataType> dependencies;
    // Loaded along with this data, which never waits for them (addLooseDependency): filled as the dependencies
    private final CopyOnWriteArrayList<DataType> looseDependencies;

    private final TYPE_SET_UP typeSetUp;

    private boolean manuallyCreated;

    // Pipeline state, main thread only (see Resources)
    boolean jobRunning;
    // Set while a step runs and its result is no longer wanted: read by the loaders (checkCancelled)
    private volatile boolean cancelled;
    boolean failed;
    boolean reloadWanted;
    boolean deleteWanted;
    boolean waitingDependencies;
    // Wanted now (by a scene, the code, a batch loaded normally), not only preloaded: its steps go first (see Resources.isUrgent)
    boolean urgent;
    // Added by addPreLoadedResource: no file to read again on reload
    boolean preloadedByCode;
    // The files of the dependencies, near or far, this data had when it failed (its load, or its last reload): one that
    // changes has it read again (ResourceWatcher). Empty once read again. An immutable list, replaced by the main thread,
    // read by the one of the watcher
    volatile List<String> failureSources = List.of();
    // Data waiting for this one to be loaded
    final List<DataType> waiters = new ArrayList<>();
    // Dependencies this data references (see DependencyGraph.acquire), released with the data
    final List<DataType> acquiredDependencies = new ArrayList<>();
    // The loose dependencies this data references (DependencyGraph.acquire), released with the data
    final List<DataType> acquiredLoose = new ArrayList<>();
    // The data that reference this one in either way, reload copies included: once for each reference
    final List<DataType> holders = new ArrayList<>();
    // The data waiting for this one as a member of the loose closure of one of their dependencies (woken, never failed
    // by it)
    final List<DataType> looseWaiters = new ArrayList<>();
    // The last walk of the loose links that met this data, and the last search by any link (DependencyGraph)
    int walk;
    int reach;
    // Loaded data that depend on this one, told when its content changes (copies are not listed)
    final List<DataType> dependents = new ArrayList<>();
    // The batch loads and the owners whose GL elements include the one of this data
    final List<GLElementHold> glElementHolds = new ArrayList<>(1);
    // Hot reload: the copy reading the new version of a loaded data, and the data a copy is for
    DataType reloadCopy;
    DataType reloadOf;

    // Increased each time the content changes (load, reload): users compare it to the version they used.
    // Written by the main thread only (nextVersion), volatile for the readers on other threads
    private volatile int version;

    /**
     * Where the loading steps of a data run: right away on the calling thread, on the main thread, on a worker, or
     * read on a worker (ResourceLoader.initWithFile) then loaded on the main thread (internLoad: a data computed by
     * what only the main thread uses).
     */
    public enum TYPE_SET_UP {
        IMMEDIATELY_IN_CURRENT_CONTEXT,
        MAIN_CONTEXT,
        THREAD_CONTEXT,
        THREAD_THEN_MAIN_CONTEXT
    }

    public DataType(TYPE_SET_UP typeSetUp, String dataName){
        super();

        this.dataName = dataName;
        this.correctlyLoaded = false;
        this.typeSetUp = typeSetUp;

        // Owned resources (model textures) get their references from worker threads
        references = Collections.synchronizedList(new ArrayList<>());
        dependencies = new CopyOnWriteArrayList<>();
        looseDependencies = new CopyOnWriteArrayList<>();
        manuallyCreated = true;
    }

    // Called by Resources when it registers this data (or creates it as a reload copy): a data has a single owner.
    // Also by the data that builds another one outside the registry (a map building its atlas)
    public final void attachTo(Resources resources) {
        Resources current = owner;
        if (current == resources)
            return;
        if (current != null)
            throw new IllegalStateException(getClass().getSimpleName() + " " + dataName
                    + " is already managed by another Resources");

        owner = resources;
    }

    // The Resources managing this data; fails while the data is not registered (created but not added yet)
    protected final Resources resources() {
        Resources current = owner;
        if (current == null)
            throw new IllegalStateException(getClass().getSimpleName() + " " + dataName
                    + " is not registered in a Resources");

        return current;
    }

    // Null while no Resources manages it
    final Resources managedBy() {
        return owner;
    }

    // The Resources managing this data, or those of the current view while it is not attached yet: for the data built
    // by code, which reads other data before being added (an atlas listing textures by name)
    protected final Resources resourcesOrCurrent() {
        Resources current = owner;
        return current != null ? current : Views.engine().resources();
    }

    final void setNotManuallyCreated(){
        manuallyCreated = false;
    }

    public final boolean isManuallyCreated(){
        return manuallyCreated;
    }

    public final TYPE_SET_UP getTypeSetUp(){
        return typeSetUp;
    }

    public final boolean hasDependencies(){
        return !dependencies.isEmpty();
    }

    final List<DataType> getDependencies(){
        return dependencies;
    }

    void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    /**
     * For the long steps of a loader (worker thread), called between two phases, before the costly one: stops the step
     * when its result would be thrown away (data no longer wanted, or read again from the start). Whatever the step
     * allocated must be released by try/finally, as for any exception.
     */
    public final void checkCancelled() {
        if (cancelled)
            throw new java.util.concurrent.CancellationException();
    }

    // A dependency is referenced by this data while it is wanted: it does not have to be listed by a batch
    public final void addDependency(DataType dependency){
        if (dependency == null)
            throw new IllegalArgumentException("Null dependency for " + getClass().getSimpleName() + " " + dataName
                    + " (unknown resource name?)");

        // Preloading again (reload) adds the same dependencies again
        dependencies.addIfAbsent(dependency);
    }

    /**
     * A data loaded along with this one, without being listed by a batch, that this one never waits for: what it
     * names and uses later (the script of the entities a script creates). Unlike a dependency, a cycle is allowed
     * (this data itself is ignored), and a reload of the other does not reload this one. What waits for this data
     * waits for these too, and for theirs. Called while preloading, as {@link #addDependency}.
     */
    public final void addLooseDependency(DataType dependency){
        if (dependency == null)
            throw new IllegalArgumentException("Null loose dependency for " + getClass().getSimpleName() + " "
                    + dataName + " (unknown resource name?)");

        if (dependency != this)
            looseDependencies.addIfAbsent(dependency);
    }

    final List<DataType> getLooseDependencies(){
        return looseDependencies;
    }

    // Name of the reference this data adds to its loose dependencies
    final String looseReference() {
        return Resources.LOOSE_REFERENCE_PREFIX + getClass().getSimpleName() + ":" + dataName;
    }

    // Name of the reference this data adds to its dependencies
    final String dependencyReference() {
        return Resources.DEPENDENCY_REFERENCE_PREFIX + getClass().getSimpleName() + ":" + dataName;
    }

    public final void removeDependency(DataType dependency){
        dependencies.remove(dependency);
    }

    public final boolean canBeLoaded(){
        for (DataType dependency : dependencies){
            if (!dependency.isLoaded()){
                return false;
            }
        }

        return true;
    }

    public final void addReference(String reference) {
        references.add(reference);
    }

    // Remove one occurrence of the reference
    public final void removeReference(String reference){
        references.remove(reference);
    }

    // Main thread: failed and not reloaded since (its fallback is used, if its type has one)
    public final boolean hasFailed() {
        return failed;
    }

    public final boolean isReferenced() {
        return !references.isEmpty();
    }

    public final String getDataName(){
        return this.dataName;
    }

    // When set up manually, call this function to notify the ending of the preloading
    public final void setPreloaded() {
        correctlyPreLoaded = true;
    }

    /**
     * Hook called after the preload (ResourceLoader.initWithFile), maybe on a worker, never with GL: compute what
     * the data needs from what was read. False (or a ResourceException) when it failed.
     */
    protected abstract boolean internLoad();

    // Load step run by Resources (maybe on a worker): the state is set afterward by loadDone, on the main thread
    final boolean runLoad() {
        if (!correctlyPreLoaded)
            throw new RuntimeException("Data " + dataName + " is not preloaded");

        return internLoad();
    }

    // Just before the read, on its thread
    final void beginRead() {
        readBegun = true;
    }

    // On failure the data stays preloaded: Resources discards it (internCancelPreload)
    final void loadDone(boolean success) {
        if (success) {
            correctlyLoaded = true;
            nextVersion();
        }
    }

    // False for a data generated by the code (no file): nothing to read again
    public boolean hasSource() {
        return true;
    }

    // Files this data is read from (watched for hot reload); empty when it has no file
    public List<String> sourcePaths() {
        return Collections.emptyList();
    }

    /**
     * Memory (bytes) this data takes once loaded on the CPU side. Until it is loaded, a guess from its files:
     * the size of the sources. Types that expand (textures) or compress override it.
     */
    public long estimatedCpuBytes() {
        long total = 0;
        for (String path : sourcePaths()) {
            long length = sourceSize(path);
            if (length > 0)
                total += length;
        }

        return total;
    }

    // Size of a file of this data in the sources of its Resources (logical path), -1 if unknown
    private long sourceSize(String path) {
        Resources current = owner;
        if (current == null)
            return -1;

        try {
            return current.sources().size(path);
        } catch (IllegalArgumentException e) {
            // Not a logical path (generated data)
            return -1;
        }
    }

    // Memory (bytes) of the card this data takes once its GL element is loaded, 0 for the data that are not sent to it
    public long estimatedGpuBytes() {
        return 0;
    }

    /**
     * The GL element a batch listing this data sends to the card during the loading ("gpu": false in the batch to
     * skip it): its class and name, the key the renderers use to share it, null when the data has none.
     */
    public Class<? extends GLElement> glElementType() {
        return null;
    }

    /**
     * Whether this dependency (strict or loose) is drawn with this data: a batch or an owner that holds this data then
     * sends the GL element of the dependency to the card too, with what it draws itself. False for a data only read to
     * compute this one (the images placed in an atlas). True by default. Main thread, once this data is read.
     */
    protected boolean drawsDependency(DataType dependency) {
        return true;
    }

    // The name of the GL element, the name of the data by default
    public String glElementName() {
        return dataName;
    }

    /**
     * For a fallback data (ResourceLoader.createFallback): its GL element is loaded as soon as the fallback data exist,
     * before anything is drawn (the program the renderers draw with when theirs is not linked), instead of being
     * sent in the next frames. Its failure stops the program. False by default.
     */
    public boolean glElementNeededBeforeDrawing() {
        return false;
    }

    // Called once per element registered (main thread), only when glElementType is not null
    public GLElement createGLElement() {
        throw new UnsupportedOperationException(getClass().getSimpleName() + " has no GL element");
    }

    /**
     * Called by the command "resources" on the main thread when the data is selected: adds what this type knows of
     * the data (its settings) to its description, without loading anything. Does nothing by default.
     */
    protected void describeDetails(JSONObject details) {}

    public final int getVersion() {
        return version;
    }

    // One writer (the main thread): the increment needs no atomic operation
    @SuppressWarnings({"NonAtomicOperationOnVolatileField", "NonAtomicVolatileUpdate"})
    private void nextVersion() {
        ++version;
    }

    /**
     * Hot reload: a new data of the same type, name and source, read and loaded apart while this one stays usable,
     * then given to swapContent. Null (default) when the type does not support it: the data is emptied then read again.
     */
    protected DataType createReloadCopy() {
        return null;
    }

    /**
     * Exchange the content (everything read or computed, not the pipeline state) with the loaded copy:
     * this data gets the new version, the copy gets the previous one and is unloaded right after (internUnload).
     */
    protected void swapContent(DataType copy) {
        throw new UnsupportedOperationException(getClass().getSimpleName() + " has a reload copy but no swapContent");
    }

    /**
     * Main thread: the copy could not read or load the new version, this data keeps its content. It can keep what
     * the copy found out meanwhile (the files to watch: a missing include, ShaderData). Nothing by default.
     */
    protected void reloadFailed(DataType copy) {}

    // A data managed by its owner outside Resources changed its content (see TextureDataAtlas.replaceContentWith)
    protected final void markContentChanged() {
        nextVersion();
    }

    // Main thread (Resources): the loaded copy becomes the content of this data, its dependencies with it
    final void takeReloadedContent(DataType copy) {
        swapContent(copy);

        List<DataType> previous = new ArrayList<>(dependencies);
        dependencies.clear();
        dependencies.addAll(copy.dependencies);
        copy.dependencies.clear();
        copy.dependencies.addAll(previous);

        List<DataType> previousLoose = new ArrayList<>(looseDependencies);
        looseDependencies.clear();
        looseDependencies.addAll(copy.looseDependencies);
        copy.looseDependencies.clear();
        copy.looseDependencies.addAll(previousLoose);

        nextVersion();
    }

    // Back to the initial state, whether the data was loaded, only preloaded, or its read stopped in the middle
    final void discard() {
        if (correctlyLoaded)
            internUnload();
        else if (correctlyPreLoaded || readBegun)
            internCancelPreload();

        readBegun = false;
        correctlyPreLoaded = false;
        correctlyLoaded = false;
    }

    /**
     * Hook called on the main thread when what was read is not loaded (no longer wanted, a load that failed), or when
     * the read itself failed or was cancelled, maybe in the middle: release what initWithFile kept (decoded files,
     * owned resources) and empty what it adds to, so that the next read starts from nothing. Does nothing by default.
     */
    protected void internCancelPreload() {}

    // Compute again a loaded data (its content changed)
    protected final void load() {
        if (!correctlyPreLoaded)
            throw new RuntimeException("Data " + dataName + " is not preloaded");

        if (internLoad()) {
            correctlyLoaded = true;
            nextVersion();
        } else {
            // Back to the initial state: an unload would otherwise wait forever for a loading that failed
            correctlyPreLoaded = false;
            Logger.Warn(Logger.CATEGORY_RESOURCES, "Can't load " + getClass().getSimpleName() + " " + dataName);
        }
    }

    protected final void unload() {
        if (!correctlyLoaded)
            return;

        internUnload();
        readBegun = false;
        correctlyPreLoaded = false;
        correctlyLoaded = false;
    }

    // Hook called on the main thread when the data is unloaded (no longer referenced, reload, end): release its content
    protected abstract void internUnload();

    public final boolean isPreLoaded() {
        return correctlyPreLoaded;
    }

    @Override
    public final boolean isLoaded() {
        return correctlyLoaded;
    }
}
