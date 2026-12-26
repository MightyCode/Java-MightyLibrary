package io.github.mightycode.mightylib.graphics;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.internal.ResourcesAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.LoadingElement;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;

/**
 * What a data needs on the card (a texture, a program, a mesh upload), created by its data (DataType.createGLElement)
 * or by the code, registered in a GLResources which loads it on the main thread with the time left in each frame.
 * Hooks: load (in steps), reload (the data changed, the current version stays in use) and unload. The other methods
 * are final.
 */
public abstract class GLElement implements LoadingElement {
    private String name;
    private boolean loaded;
    private boolean loadStarted;
    // The first loading threw a ResourceException: waits for one of its data to be reloaded (GLResources.dataReloaded)
    private boolean failed;

    public final String getName() {
        return name;
    }

    /** Its type and its name, for the log. */
    @Override
    public String toString() { return getClass().getSimpleName() + " " + name; }

    void setName(String name) {
        this.name = name;
    }

    // The GLResources holding this element, set when it registers it: an element has a single owner
    private volatile GLResources owner;

    // The type it is registered under in its GLResources (a subtype is registered under its base type: FallbackShader)
    Class<? extends GLElement> registeredType;

    final void attachTo(GLResources glResources) {
        if (owner == glResources)
            return;

        if (owner != null)
            throw new IllegalStateException(getClass().getSimpleName() + " " + name
                    + " is already managed by another GLResources");

        owner = glResources;
    }

    // The GLResources holding this element; fails while it is not registered
    protected final GLResources glResources() {
        GLResources current = owner;
        if (current == null)
            throw new IllegalStateException(getClass().getSimpleName() + " " + name
                    + " is not registered in a GLResources");

        return current;
    }

    private int reference;
    // References wanting the element now (renderers, loaded batches), the others only preload it
    private int urgentReference;

    private final ArrayList<DataType> resourceDependencies;

    public GLElement(){
        reference = 0;
        resourceDependencies = new ArrayList<>();
    }

    // The element also waits for this data (and is blocked by its failure)
    public final void addResourceDependency(DataType data) {
        resourceDependencies.add(data);
    }

    void addReference(boolean urgent) {
        ++reference;
        if (urgent)
            ++urgentReference;
    }

    void removeReference(boolean urgent) {
        --reference;
        if (urgent)
            --urgentReference;
    }

    void clearReferences() {
        reference = 0;
        urgentReference = 0;
    }

    boolean isReferenced(){
        return reference != 0;
    }

    boolean isUrgent() {
        return urgentReference != 0;
    }

    public final int getNumberReference() {
        return reference;
    }

    public final int getNumberUrgentReference() {
        return urgentReference;
    }

    /**
     * Load the element, or a step of it (false until done). An expected failure (the data is wrong, not the code:
     * a shader that does not compile) throws a ResourceException, after deleting what the element created:
     * the element is then failed, its users get the fallback until one of its data is reloaded.
     */
    public abstract boolean load(int remainingMilliseconds);

    @Override
    public final boolean isLoaded(){
        return loaded;
    }

    // Its loading started (its dependencies were ready), maybe not ended: it may hold GL objects
    boolean isLoadStarted() {
        return loadStarted;
    }

    // Its first loading failed (ResourceException): its users get the fallback until one of its data is reloaded
    public final boolean hasFailed() {
        return failed;
    }

    /**
     * Still on its way: neither loaded, nor failed (itself or one of its data). What it draws is not drawn meanwhile;
     * the fallback only shows a failure.
     */
    public final boolean isPending() {
        return !loaded && !blockedByFailure();
    }

    // One of its data was reloaded: it is tried again
    void clearFailure() {
        failed = false;
        loadStarted = false;
    }

    // It waits for data: each one that nothing loads is reported (ResourcesAccess.isAwaited)
    void reportUnheldData() {
        for (DataType data : resourceDependencies)
            ResourcesAccess.resources().isAwaited(data);
    }

    // Made from a data read from a file: a batch or an owner can hold it before it is drawn
    boolean isMadeFromSource() {
        for (DataType data : resourceDependencies) {
            if (data.hasSource())
                return true;
        }

        return false;
    }

    // True when this element was made from the data (it is tried again when the data is reloaded)
    boolean dependsOn(DataType data) {
        return resourceDependencies.contains(data);
    }

    /**
     * Load the element, or continue its loading when it is done in several steps (load returns false until finished).
     * remainingMilliseconds is the time left in the frame, it can be 0: do at least one short step anyway.
     * @return true if a loading step was done, false if the dependencies are not loaded yet
     */
    boolean loadByResource(int remainingMilliseconds) {
        for (DataType type : resourceDependencies) {
            if (!type.isLoaded()){
                return false;
            }
        }


        // Only printed once the dependencies are ready and once per element, even if loaded in several steps
        if (!loadStarted) {
            if (Logger.isEnabled(ELogLevel.DEBUG, Logger.CATEGORY_GL))
                Logger.Debug(Logger.CATEGORY_GL, "Loading gl (" + this.getClass().getSimpleName() + ") " + this.getName());
            loadStarted = true;
        }

        try {
            loaded = load(remainingMilliseconds);
        } catch (ResourceException e) {
            loaded = false;
            failed = true;
            // Strict resources (debug mode, test kit): a bug of the project, else a fallback expected by a mod or a player
            Logger.Log(owner != null && owner.isStrict() ? ELogLevel.ERROR : ELogLevel.WARNING, Logger.CATEGORY_RESOURCES,
                    getClass().getSimpleName() + " " + name + " failed: " + e.getMessage() + ", its fallback is used", null);
        }
        return true;
    }

    // This element or a data needed by it failed: it waits for a reload, its users get the fallback meanwhile
    boolean blockedByFailure() {
        if (failed)
            return true;

        for (DataType type : resourceDependencies) {
            if (type.hasFailed())
                return true;
        }

        return false;
    }

    // ---- Sent again (its data was reloaded) while it stays usable ----

    private boolean reloadQueued;

    // Queue the element to be sent again by GLResources (once, until it is done)
    protected final void requestReload() {
        if (!loaded || reloadQueued)
            return;

        reloadQueued = true;
        glResources().queueReload(this);
    }

    /**
     * Send the element again, in steps like load, while the current version stays in use.
     * An expected failure throws a ResourceException, after deleting what the new version created:
     * the element keeps its current version (it is not failed).
     * @return true once done (by default nothing to do)
     */
    protected boolean reload(int remainingMilliseconds) {
        return true;
    }

    boolean reloadByResource(int remainingMilliseconds) {
        boolean done;
        try {
            done = !loaded || reload(remainingMilliseconds);
        } catch (ResourceException e) {
            done = true;
            Logger.Warn(Logger.CATEGORY_RESOURCES, getClass().getSimpleName() + " " + name + " could not be reloaded: "
                    + e.getMessage() + ", the previous version is kept");
        }

        if (done)
            reloadQueued = false;

        return done;
    }

    // Hook called on the main thread when no one references the element anymore: delete its OpenGL objects
    public abstract void unload(int remainingMilliseconds);

    void unloadByResource(int remainingMilliseconds) {
        if (Logger.isEnabled(ELogLevel.DEBUG, Logger.CATEGORY_GL))
            Logger.Debug(Logger.CATEGORY_GL, "Unloading gl (" + this.getClass().getSimpleName() + ") " + this.getName());
        if (reference != 0)
            return;

        unload(remainingMilliseconds);
        loaded = false;
        loadStarted = false;
        failed = false;
        reloadQueued = false;
    }
}
