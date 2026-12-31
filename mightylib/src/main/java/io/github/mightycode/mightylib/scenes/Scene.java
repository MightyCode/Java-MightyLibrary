package io.github.mightycode.mightylib.scenes;

import io.github.mightycode.mightylib.graphics.debug.internal.DebugAccess;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.GLResources;
import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.color.PictureSettings;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.Cutout2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal.CutoutAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.internal.LightAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.internal.ScreenEffectAccess;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.utils.*;
import io.github.mightycode.mightylib.graphics.surface.IGLBindable;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.graphics.renderer._2D.VirtualSceneRenderer;
import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.IDrawSortKey;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.Batches2D;
import io.github.mightycode.mightylib.replay.internal.ReplaysAccess;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.scenes.camera.Camera;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import io.github.mightycode.mightylib.scenes.camera.Camera3DCreationInfo;
import io.github.mightycode.mightylib.scenes.camera.internal.CameraRegistry;
import io.github.mightycode.mightylib.scenes.internal.ScenesAccess;
import io.github.mightycode.mightylib.scenes.screen.ScreenStack;
import io.github.mightycode.mightylib.scenes.screen.internal.ScreensAccess;
import io.github.mightycode.mightylib.scheduling.Phases;
import io.github.mightycode.mightylib.scheduling.Scheduler;
import io.github.mightycode.mightylib.scheduling.internal.SchedulingAccess;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.math.UUID;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.lwjgl.opengl.GL11.*;

/**
 * A screen of the game: what the engine updates and displays in a window, one scene at a time per window.
 * Extend it and override its hooks: getInvolvedBatch, init (declare the resources), launch (create the objects),
 * update, postUpdate, display, unload and release. The state of the scene is reached through methods: context(),
 * resources(), glResources(), camera2D(), camera3D(), sceneManager(), args().
 */
public abstract class Scene extends UUID implements IUpdatableDisplayable, IView {
    static {
        ScenesAccess.setState(new ScenesAccess.ISceneState() {
            @Override
            public List<Phases<?>> phasesOf(Scene scene) {
                return List.copyOf(scene.phases);
            }

            @Override
            public Scheduler existingScheduler(Scene scene) {
                return scene.scheduler;
            }

            @Override
            public void saving(Scene scene, GameSave save) {
                if (!scene.savable)
                    return;
                try (Views.Scope ignored = Views.enter(scene)) {
                    scene.onSaving(save);
                }
            }
        });
    }

    private final Engine engine;
    private final Resources resources;
    private final GLResources glResources;
    // The 2D batch of the view, created at the first use
    private DrawBatch2D batch2D;
    // The 2D lighting, made by enableLighting2D (null: nothing lit)
    private Lighting2D lighting2D;
    // The full screen effects, made by enableScreenEffects2D (null: none)
    private ScreenEffects2D screenEffects2D;
    // The cutout image, made by enableCutout2D (null: nothing cut)
    private Cutout2D cutout2D;
    private DebugDraw2D debugDraw;
    // Its debug drawings were drawn in the current display
    private boolean debugDrawn;

    // The window of the view that creates the scene, then the main window of the scene manager that adopts it
    private WindowContext mainContext;
    private Camera3D main3DCamera;
    private Camera2D main2DCamera;
    private Camera2D screen2DCamera;
    private SceneManagerInterface sceneManagerInterface;
    private VirtualSceneRenderer scRenderer;

    // Copy on write: objects can be added or removed while the lists are iterated (update, display...)
    private final List<IUpdatable> updatables = new CopyOnWriteArrayList<>();
    private final List<IDisplayable> displayables = new CopyOnWriteArrayList<>();

    private TemplateSceneLoading loadingScene = null; // can be null
    private boolean isWaitingForLoading = false;
    // launch() was called, the loading waits for the GL elements
    private boolean launched = false;
    // From the end of launch() to the end of unload(): what onSaving reads exists
    private boolean savable;
    // What the window shows until this scene or its loading scene is displayed; null for a loading scene
    private LastImage lastImage;
    // The real time at which the scene was set, and its loading scene displayed (negative: not displayed)
    private double waitingSince;
    private double loadingShownSince;
    // The scene was displayed once it was loaded
    private boolean displayed;
    // The last display went through the surface: the window shows its image
    private boolean surfaceShown;
    // The surface is now the last image: no longer unloaded with the scene
    private boolean surfaceGiven;

    // Made when they are first asked for; the phases by their enum, and in the order they were made
    private Scheduler scheduler;
    private final Map<Class<?>, Phases<?>> phasesByType = new HashMap<>();
    private final List<Phases<?>> phases = new ArrayList<>();
    // The scene is left: nothing asked from then on is called
    private boolean scheduledClosed;
    // The screens over the scene, made when they are first asked for (null: none was ever open)
    private ScreenStack screens;
    // They were drawn in the current display
    private boolean screensDrawn;

    private static final long GL_LOADING_WARNING_NANOS = 10_000_000_000L;
    private long glLoadingStart = 0;
    private boolean glLoadingWarned = false;

    // The initial one of OpenGL until the scene sets one; applied before each display (the final pass leaves the
    // border color of the window)
    private float[] clearColor = {0f, 0f, 0f, 0f};
    private ERenderColorSpace colorSpace = ERenderColorSpace.INHERIT;
    // Null: those of the engine
    private String finalPassShader;
    private PictureSettings picture;

    private String[] args;

    private final Camera3DCreationInfo cameraParameters;

    // Cameras reachable by the camera command
    private final CameraRegistry cameras = new CameraRegistry();

    // A scene belongs to the engine of the view that creates it, and to the window of the scene manager that adopts
    // it (the window of the creator until then: a view of another window may make the next scene)
    public Scene(Camera3DCreationInfo info) {
        IView creator = Views.current();
        engine = creator.engine();
        resources = engine.resources();
        glResources = engine.glResources();
        mainContext = creator.context();

        if (info == null) {
            cameraParameters = new Camera3DCreationInfo();
            cameraParameters.fovDegrees = Camera3D.DEFAULT_VIEW_ANGLE_DEGREES;
            cameraParameters.initialPosition = new Vector3f(0, 0, 0);
        } else {
            cameraParameters = info;
        }

        sceneManagerInterface = null;
    }

    public Scene(){
        this(null);
    }

    /**
     * Open a window drawn by the view, belonging to this scene: closed when the scene is left unless the
     * configuration makes it persistent. By default, its parent is the window of the scene.
     */
    protected final WindowContext openWindow(WindowConfig config, WindowView view, String... args) {
        return mainContext.getContext().openWindow(config, view, args);
    }

    // ---- IView ----

    @Override
    public final Engine engine() { return engine; }

    @Override
    public final WindowContext context() { return mainContext; }

    @Override
    public final Camera2D camera2D() {
        if (main2DCamera == null)
            throw new IllegalStateException("The cameras of " + getClass().getSimpleName() + " exist from launch() on");

        return main2DCamera;
    }

    /**
     * The camera of the screen: the virtual size of the window, 1 pixel per unit, its origin at the top left, never
     * moved nor zoomed by the engine; for the GUI, the fixed texts and the debug drawings in screen space. Exists from
     * launch() on.
     */
    @Override
    public final Camera2D screenCamera2D() {
        if (screen2DCamera == null)
            throw new IllegalStateException("The cameras of " + getClass().getSimpleName() + " exist from launch() on");

        return screen2DCamera;
    }

    @Override
    public final ERenderColorSpace colorSpace() {
        return colorSpace;
    }

    /**
     * The color space of the draws of this view: LINEAR (a lit scene), GAMMA, or INHERIT (the default) for the one
     * of the engine. A renderer may still override it. Takes effect at the next draw, at any time.
     */
    public final void setColorSpace(ERenderColorSpace colorSpace) {
        this.colorSpace = Objects.requireNonNull(colorSpace, "colorSpace");
    }

    @Override
    public final String finalPassShader() {
        return finalPassShader;
    }

    // The shader of the final pass of this view (name of a ShaderData), null for the one of the engine
    public final void setFinalPassShader(String shaderName) {
        finalPassShader = shaderName;
    }

    @Override
    public final PictureSettings picture() {
        return picture;
    }

    // The settings of the final pass of this view, null for those of the engine (the player's)
    public final void setPicture(PictureSettings picture) {
        this.picture = picture;
    }

    @Override
    public final Camera3D camera3D() {
        if (main3DCamera == null)
            throw new IllegalStateException("The cameras of " + getClass().getSimpleName() + " exist from launch() on");

        return main3DCamera;
    }

    // The resources of the engine (CPU side: declare, reference, read)
    protected final Resources resources() { return resources; }

    // The GL elements of the engine (GPU side of the resources)
    protected final GLResources glResources() { return glResources; }

    /** The 2D batch of the scene: its batched draws, sent at its barriers and at the end of display. */
    @Override
    public final DrawBatch2D batch2D() {
        if (batch2D == null)
            batch2D = Batches2D.of(engine).createBatch(getClass().getSimpleName());
        return batch2D;
    }

    /**
     * Enables the 2D lighting of the scene (from launch() on): its light image is drawn at each frame when the scene
     * starts drawing its surface (setVirtualScene), and what is drawn with the camera of the lighting (camera2D() by
     * default) is lit. Called again: the same lighting. Deleted when the scene is left.
     */
    public final Lighting2D enableLighting2D() {
        if (scRenderer == null)
            throw new IllegalStateException("The lighting of " + getClass().getSimpleName()
                    + " exists from launch() on");

        if (lighting2D == null) {
            lighting2D = LightAccess.lighting().create(this, scRenderer.getFrameBuffer());
            BatchAccess.drawBatch().setLight(batch2D(), LightAccess.lighting().viewLight(lighting2D));
        }
        return lighting2D;
    }

    /**
     * Enables the cutout image of the scene (from launch() on): the zones of its set are drawn into it at each frame
     * when the scene starts drawing its surface (setVirtualScene), before the light image, and the draws whose
     * material reads it (Material.setCutout) are seen only outside or only inside the zones. Called again: the same
     * image. Deleted when the scene is left.
     */
    public final Cutout2D enableCutout2D() {
        if (scRenderer == null)
            throw new IllegalStateException("The cutout image of " + getClass().getSimpleName()
                    + " exists from launch() on");

        if (cutout2D == null) {
            cutout2D = CutoutAccess.cutout().create(this, scRenderer.getFrameBuffer());
            BatchAccess.drawBatch().setCutout(batch2D(), CutoutAccess.cutout().viewCutout(cutout2D));
        }
        return cutout2D;
    }

    /**
     * Enables the full screen effects of the scene (from launch() on): the effects added to the chain are applied to
     * the image of its surface when the scene ends drawing it (setAndDisplayRealScene), or earlier in the frame where
     * the scene calls ScreenEffects2D.apply (before its interface). Called again: the same chain. An empty chain
     * costs nothing. Deleted when the scene is left.
     */
    public final ScreenEffects2D enableScreenEffects2D() {
        if (scRenderer == null)
            throw new IllegalStateException("The screen effects of " + getClass().getSimpleName()
                    + " exist from launch() on");

        if (screenEffects2D == null)
            screenEffects2D = ScreenEffectAccess.effects().create(this, scRenderer.getFrameBuffer());
        return screenEffects2D;
    }

    /** The full screen effects of the scene, null until enableScreenEffects2D. */
    @Override
    public final ScreenEffects2D screenEffects2D() {
        return screenEffects2D;
    }

    /** The cutout image of the scene, null until enableCutout2D. */
    @Override
    public final Cutout2D cutout2D() {
        return cutout2D;
    }

    /** The 2D lighting of the scene, null until enableLighting2D. */
    @Override
    public final Lighting2D lighting2D() {
        return lighting2D;
    }

    /**
     * The debug drawings of the scene: drawn over it at the end of its display (after the final pass of
     * setAndDisplayRealScene, at the resolution of the window), dropped when the scene is left.
     */
    @Override
    public final DebugDraw2D debugDraw() {
        if (debugDraw == null)
            debugDraw = DebugAccess.debugDraw2D().create(engine.debugDraws(), this, getClass().getSimpleName());
        return debugDraw;
    }

    // Once per frame, at the end of the drawing of the scene
    private void drawDebug() {
        if (debugDraw == null || debugDrawn)
            return;

        debugDrawn = true;
        DebugAccess.debugDraw2D().drawFrame(debugDraw, batch2D());
    }

    /**
     * The order of the batched 2D draws of the scene (IDrawSortKey, DrawSortKeys), null for the order they are asked
     * (the default, nothing sorted).
     */
    public final void setDrawSortKey(IDrawSortKey sortKey) {
        batch2D().setDrawSortKey(sortKey);
    }

    // Changes the scene of the window, preloads the next one or quits the game; null before init()
    protected final SceneManagerInterface sceneManager() { return sceneManagerInterface; }

    // A copy of the arguments the scene was set with (scene command, setNewScene): known from getInvolvedBatch
    // on, empty before
    protected final String[] args() {
        return args == null ? new String[0] : args.clone();
    }

    private void initGlobalParameters(){
        main3DCamera = mainContext.createCamera(cameraParameters);
        main2DCamera = new Camera2D(mainContext.getWindow().getInfo(), new Vector2f(0,0));
        main2DCamera.setPixelsPerUnit(engine.config().getPixelsPerUnit());
        screen2DCamera = new Camera2D(mainContext.getWindow().getInfo(), new Vector2f(0, 0));

        cameras.clear();
        registerCamera(main3DCamera, "main3D");
        registerCamera(main2DCamera, "main2D");
    }

    /**
     * Make a camera reachable by the camera command (by its id or its name), the main cameras are registered.
     */
    public final void registerCamera(Camera camera, String name) {
        cameras.register(camera, name);
    }

    public final void unregisterCamera(Camera camera) {
        cameras.unregister(camera);
    }

    /** The cameras registered in this scene, in their order of registration; read only. */
    public final List<Camera> getCameras() {
        return cameras.list();
    }

    /** The camera registered in this scene with this id or name, {@code null} if none. */
    public final Camera findCamera(String idOrName) {
        return cameras.find(idOrName);
    }

    /**
     * Hook called when the scene is set, after getInvolvedBatch and createLoadingScene, before its resources are
     * loaded: declare or reference what the scene needs here. The cameras and the virtual scene do not exist yet.
     * No need to call super.
     */
    public void init(String[] args) {}

    /**
     * Hook called once the resources are loaded: create the renderers and objects here. The cameras and the
     * virtual scene exist. The scene is displayed once the GL elements it asked for are loaded. No need to call
     * super.
     */
    public void launch(String[] args) {}

    /**
     * Hook called when the scene is set, before init: the scene displayed while this one loads, once that lasts longer
     * than its delay (the loading scene of the game by default). Null for none: the last image of the previous scene
     * stays until this one is ready. The engine launches and unloads it.
     */
    protected TemplateSceneLoading createLoadingScene(String[] args) {
        return sceneManagerInterface.createDefaultLoadingScene();
    }

    /**
     * Hook called before launch: the surface on which the scene is drawn (setVirtualScene) before being scaled to
     * the window (setAndDisplayRealScene). Unloaded by super.unload(). Null (the default): a surface made by the
     * engine, filtered as the scale mode of the window asks (INTEGER: nearest, FIT: linear); a given one keeps its
     * parameters.
     */
    protected IGLBindable createVirtualSceneBindable() {
        return null;
    }

    // lastImage: the one of the manager, already holding the image of the scene left
    final void initByManager(String[] args, LastImage lastImage) {
        try (Views.Scope ignored = Views.enter(this)) {
            // The code of the scene draws in its window: its OpenGL context is the current one
            mainContext.getWindow().bindWindow();
            this.args = args;
            isWaitingForLoading = true;
            launched = false;
            savable = false;
            this.lastImage = lastImage;
            waitingSince = engine.time().realTime();
            loadingShownSince = -1;
            displayed = false;
            surfaceShown = false;

            loadingScene = createLoadingScene(args);
            if (loadingScene != null) {
                // Lets the loading scene leave the loading (a key to go back to the menu...)
                loadingScene.adopt(sceneManagerInterface, mainContext);
                loadingScene.launchByManager(args);
            }

            init(args);
        }
    }

    final void launchByManager(String[] args) {
        try (Views.Scope ignored = Views.enter(this)) {
            // The code of the scene draws in its window: its OpenGL context is the current one
            mainContext.getWindow().bindWindow();
            this.args = args;
            initGlobalParameters();

            scRenderer = new VirtualSceneRenderer(mainContext.getWindow().getInfo(), createVirtualSceneBindable());
            surfaceGiven = false;

            launch(args);
            savable = true;
        }
    }

    public final void addUpdatable(IUpdatable updatable){
        updatables.add(updatable);
    }

    public final void addDisplayable(IDisplayable displayable){
        displayables.add(displayable);
    }

    public final void addUpdatableAndDisplayable(IUpdatableDisplayable object){
        addUpdatable(object);
        addDisplayable(object);
    }

    public final void removeUpdatable(IUpdatable updatable){
        updatables.remove(updatable);
    }

    public final void removeDisplayable(IDisplayable displayable){
        displayables.remove(displayable);
    }

    public final void removeUpdatableAndDisplayable(IUpdatableDisplayable object){
        removeUpdatable(object);
        removeDisplayable(object);
    }


    boolean isWaitingForLoading() {
        return isWaitingForLoading;
    }

    // launch() was called: the cameras, renderers and objects of the scene exist
    public final boolean isLaunched() {
        return launched;
    }

    /**
     * A command of this scene, run under it (its view and the OpenGL context of its window), removed when the
     * scene is left, even during its loading. It can be typed while the scene loads: CommandCondition.launched on the root of its syntax.
     * The same scene shown in several windows has the command in each: the window targeted by the commands runs it.
     * @throws IllegalArgumentException if a command of the engine, the game or this scene has the same identifier
     */
    protected final void addCommand(BaseCommand command) {
        engine.commands().register(command, CommandOwner.Of(this, "scene"));
    }

    /**
     * The scheduler of the scene, in the time of the game: what it holds is moved by the engine before each
     * {@link #update()}, once the scene is loaded, waits in a pause and is cancelled when the scene is left; the actions
     * to save ({@link Scheduler#saved}, after {@link Scheduler#keepIn}) wait in the save for its next declarations.
     */
    public final Scheduler scheduler() {
        if (scheduler == null)
            scheduler = new Scheduler(engine.time().game());
        return scheduler;
    }

    /**
     * The phases of the scene named by this enum, always the same for an enum. Moved by the engine as
     * {@link #scheduler()}, after it and before {@link #update()}: nothing of them is called in a pause, so read the key
     * that ends the pause in {@code update()}. A phase entered during a tick by an action of the scene moves from the
     * next one. Left in the middle of a phase, the scene cancels it without calling its exit, and enters no other one:
     * {@link #unload()} releases what the scene made.
     */
    @SuppressWarnings("unchecked")
    public final <E extends Enum<E>> Phases<E> phases(Class<E> type) {
        Phases<?> made = phasesByType.get(type);
        if (made == null) {
            made = new Phases<>(type);
            phasesByType.put(type, made);
            phases.add(made);
            if (scheduledClosed)
                SchedulingAccess.phases().close(made);
        }
        // Made just above from the class that is its key
        return (Phases<E>) made;
    }

    /**
     * The screens over the scene: a pause, a confirmation, an inventory. While one is open, the scene is still updated
     * and drawn, but reads no input. They are closed when the scene is left, before {@link #unload()}.
     */
    public final ScreenStack screens() {
        if (screens == null) {
            screens = ScreensAccess.stack().create(this);
            if (scheduledClosed)
                ScreensAccess.stack().close(screens);
        }
        return screens;
    }

    // Once per frame, over the image of the scene: on its surface, else on the window
    private void drawScreens(boolean onSurface) {
        if (screens == null || screensDrawn)
            return;

        screensDrawn = true;
        if (!ScreensAccess.stack().isDrawn(screens))
            return;

        // The draws of the scene first, whatever it left bound
        clearScissor();
        if (onSurface) {
            scRenderer.bindFrameBuff();
        } else {
            GLContext.current().bindWindowFramebuffer();
            mainContext.getWindow().setRealViewport();
        }
        ScreensAccess.stack().display(screens);
    }

    private void updateScheduled() {
        IClock game = engine.time().game();
        if (!game.advanced())
            return;
        SchedulingAccess.IPhasesOfScene access = SchedulingAccess.phases();
        // Phases made or entered meanwhile move from the next tick
        int count = phases.size();
        for (int i = 0; i < count; ++i)
            access.tickStarted(phases.get(i));
        if (scheduler != null)
            scheduler.update();
        for (int i = 0; i < count; ++i)
            access.move(phases.get(i), game.delta());
    }

    // The scene is left: its screens closed first, their code may still ask the scene for something. Not private: also
    // called on the loading scene, by its own type
    final void closeScheduled() {
        if (screens != null)
            ScreensAccess.stack().close(screens);
        scheduledClosed = true;
        if (scheduler != null)
            SchedulingAccess.owned().leave(scheduler);
        for (Phases<?> made : phases)
            SchedulingAccess.phases().close(made);
    }

    // The same scene is set again after it was left: what its unload asked is forgotten, unless it is to save
    private void openScheduled() {
        scheduledClosed = false;
        if (screens != null)
            ScreensAccess.stack().reopen(screens);
        if (scheduler != null)
            SchedulingAccess.owned().leave(scheduler);
        for (Phases<?> made : phases)
            SchedulingAccess.phases().open(made);
    }

    // The batches held by its screens, kept by unloadByManager: given back with those of the scene
    final void unloadScreenBatches() {
        if (screens != null)
            ScreensAccess.stack().unloadBatches(screens);
    }

    // The loading scene is left: its framebuffer, texts and textures would leak at each scene change otherwise
    private void leaveLoadingScene() {
        // Its image, if it was displayed, stays until this scene is displayed
        if (lastImage != null)
            loadingScene.giveSurface(lastImage);
        loadingScene.closeScheduled();
        loadingScene.unloadScreenBatches();
        loadingScene.unload();
        loadingScene = null;
    }

    // The scene is left: the image the window shows becomes the last one, with the surface it was drawn on. Nothing if
    // the last display did not go through the surface, or if its final pass was not ready: kept, its program still
    // awaited would hold back the next scene. Not private: also called on the loading scene, by its own type
    final void giveSurface(LastImage lastImage) {
        if (!surfaceShown || !scRenderer.isImageShown())
            return;

        lastImage.keep(scRenderer);
        surfaceGiven = true;
        surfaceShown = false;
    }

    // Before initByManager: the scene is run by this manager, in this window
    final void adopt(SceneManagerInterface sceneManagerInterface, WindowContext window) {
        this.sceneManagerInterface = sceneManagerInterface;
        mainContext = window;
        if (scheduledClosed)
            openScheduled();
    }

    // Before getInvolvedBatch, which may read them
    final void setArgs(String[] args) {
        this.args = args;
    }

    final void updateByManager(){
        try (Views.Scope ignored = Views.enter(this)) {
            // The code of the scene draws in its window: its OpenGL context is the current one
            mainContext.getWindow().bindWindow();
            if (isWaitingForLoading) {
                if (loadingScene != null)
                    loadingScene.updateByManager();
            } else {
                // A new tick: the drawings of one frame asked by the previous tick are replaced by those of this one
                if (debugDraw != null)
                    DebugAccess.debugDraw2D().updateStarted(debugDraw);
                updateScheduled();
                // The effects move before the scene reads or changes them
                if (screenEffects2D != null)
                    ScreenEffectAccess.effects().update(screenEffects2D);
                update();
                // What the scene and the screen on top asked is applied after both
                if (screens != null)
                    ScreensAccess.stack().update(screens);
            }
        }
    }

    /**
     * Hook called at each update once the scene is displayed. Call super.update() to update the objects added
     * with addUpdatable.
     */
    @Override
    public void update() {
        for (IUpdatable updatable : updatables) {
            updatable.update();
        }
    }

    void postUpdateByManager(){
        try (Views.Scope ignored = Views.enter(this)) {
            // The code of the scene draws in its window: its OpenGL context is the current one
            mainContext.getWindow().bindWindow();
            if (isWaitingForLoading) {
                if (loadingScene != null)
                    loadingScene.postUpdateByManager();
            } else {
                postUpdate();
            }
        }
    }

    // Hook called after update. Call super.postUpdate() to post-update the objects added with addUpdatable.
    @Override
    public void postUpdate() {
        for (IUpdatable updatable : updatables) {
            updatable.postUpdate();
        }
    }

    /*
     * Loading in two phases, during which the last image of the previous scene stays, then the loading scene once its
     * delay is over:
     * 1. the resources are loaded (CPU, workers), then launch() creates the scene objects;
     * 2. the GL elements they asked for are sent with the time left in each frame,
     *    then the scene is displayed and updated: its first frame is complete.
     */
    final void displayByManager() {
        try (Views.Scope ignored = Views.enter(this)) {
            // The code of the scene draws in its window: its OpenGL context is the current one
            mainContext.getWindow().bindWindow();
            debugDrawn = false;
            screensDrawn = false;
            surfaceShown = false;
            display0();
            // A scene drawn without virtual scene: its screens and its debug drawings at the end
            if (!isWaitingForLoading) {
                drawScreens(false);
                drawDebug();
                if (screens != null)
                    ScreensAccess.stack().endFrame(screens);
            }
            // The draws of the scene are sent before another view draws
            if (batch2D != null)
                BatchAccess.drawBatch().endView(batch2D);
        }
    }

    private void display0() {
        if (isWaitingForLoading) {
            displayWaiting();
        } else {
            if (!displayed) {
                displayed = true;
                if (lastImage != null)
                    lastImage.release();
            }
            applyClearColor();
            refreshCameras();
            display();
        }
    }

    private void displayWaiting() {
        boolean ready = launched && !glResources.hasElementsToLoad();
        boolean loadingShown = isLoadingSceneShown(ready);
        if (loadingShown) {
            loadingScene.displayByManager();
            lastImage.release();
        } else {
            clearScissor();
            lastImage.display(mainContext.getWindow());
        }

        if (!launched) {
            boolean resourcesLoaded = loadingScene != null ? loadingScene.isFinished() : resources.finishedCurrentLoading();
            if (resourcesLoaded) {
                launched = true;
                if (engine.sceneManager() != null && engine.sceneManager().getCurrentScene() == this)
                    ReplaysAccess.replays().sceneLaunching(engine.replays(), this);
                launchByManager(args);
            }
        } else if (!ready) {
            warnIfGLLoadingIsLong();
        } else if (!loadingShown || engine.time().realTime() - loadingShownSince >= loadingScene.loadingScreenMinimumTime()) {
            isWaitingForLoading = false;
            if (loadingScene != null)
                leaveLoadingScene();
        }
    }

    // Once displayed, it stays until the scene is; never displayed for a scene that is ready
    private boolean isLoadingSceneShown(boolean ready) {
        if (loadingScene == null)
            return false;
        if (loadingShownSince >= 0)
            return true;

        double now = engine.time().realTime();
        if (ready || now - waitingSince < loadingScene.loadingScreenDelay())
            return false;

        loadingShownSince = now;
        return true;
    }

    // An element whose dependencies never load keeps the loading screen forever: say which one
    private void warnIfGLLoadingIsLong() {
        if (glLoadingStart == 0) {
            glLoadingStart = System.nanoTime();
        } else if (!glLoadingWarned && System.nanoTime() - glLoadingStart > GL_LOADING_WARNING_NANOS) {
            glLoadingWarned = true;
            Logger.Warn(Logger.CATEGORY_ENGINE, getClass().getSimpleName() + " still waits for GL elements : " + glResources.describeWaitingElements());
        }
    }

    /**
     * Hook called at each frame once the scene is loaded, with the OpenGL context of its window current. Usually
     * setVirtualScene(), clear(), the drawing, then setAndDisplayRealScene(). super.display() draws the objects
     * added with addDisplayable.
     */
    @Override
    public void display() {
        for (IDisplayable displayable : displayables)
            displayable.display();
    }

    // Draw on the virtual scene (createVirtualSceneBindable), at its resolution
    protected final void setVirtualScene(){
        // Before those who read the size of the surface
        scRenderer.followWindow();
        // The cutout image, then the light image, once per frame, read by the draws of the surface
        if (cutout2D != null)
            CutoutAccess.cutout().frameStarted(cutout2D);
        if (lighting2D != null)
            LightAccess.lighting().frameStarted(lighting2D);
        if (screenEffects2D != null)
            ScreenEffectAccess.effects().surfaceStarting(screenEffects2D);
        scRenderer.bindFrameBuff();
    }

    // Draw on the window again and display the virtual scene on it, scaled
    protected final void setAndDisplayRealScene(){
        // The full screen effects over the whole surface, unless the scene applied them earlier (before its interface)
        if (screenEffects2D != null)
            ScreenEffectAccess.effects().surfaceEnding(screenEffects2D);
        // The debug views of the lighting over the whole surface (light show occlusion), out of the effects
        if (lighting2D != null)
            LightAccess.lighting().surfaceEnding(lighting2D);
        if (cutout2D != null)
            CutoutAccess.cutout().surfaceEnding(cutout2D);
        drawScreens(true);
        scRenderer.unbindFrameBuff();
        // A scissor of the virtual scene left enabled would cut the final pass (the window has another size)
        clearScissor();
        // The borders around the image cleared, then the image rectangle
        mainContext.getWindow().beginFinalPass();

        scRenderer.display();
        surfaceShown = true;
        // The debug drawings over the image, at the resolution of the window (viewport of the image)
        drawDebug();
    }

    /**
     * Limits the next draws (and clears) to a rectangle of the surface of the view, in pixels of the virtual scene,
     * origin at the bottom left: to draw the same thing in several modes side by side. Undone by clearScissor,
     * and by setAndDisplayRealScene.
     */
    protected final void setScissor(int x, int y, int width, int height) {
        GLContext.FlushCurrentDraws(GLContext.CAUSE_SCISSOR);
        int scale = scRenderer != null ? scRenderer.boundSurfaceScale() : 1;
        GLContext.currentState().scissor(x * scale, y * scale, width * scale, height * scale);
    }

    protected final void clearScissor() {
        GLContext.FlushCurrentDraws(GLContext.CAUSE_SCISSOR);
        GLContext.currentState().disableScissor();
    }

    // With a 2D lighting, the clear color is drawn again, lit (Lighting2D.setClearLit)
    protected final void clear() {
        GLContext.ClearColorAndDepth();
        if (lighting2D != null)
            LightAccess.lighting().cleared(lighting2D, clearColor);
    }

    // The clear color is a global GL state: kept by the scene and applied again before each of its displays,
    // so the loading scene (displayed after launch) or another scene can't replace it
    protected final void setClearColor(Color4f color) { setClearColor(color.getR(), color.getG(), color.getB(), color.getA());}
    protected final void setClearColor(float color1, float color2, float color3, float alpha){
        clearColor = new float[]{color1, color2, color3, alpha};
        glClearColor(color1, color2, color3, alpha); }
    protected final void setClearColor(int color1, int color2, int color3, float alpha){
        setClearColor((float)color1/255, (float)color2/255, (float)color3/255, alpha); }
    protected final void setClearColor(float color1, float color2, float color3){
        setClearColor(color1, color2, color3, 1f);}
    protected final void setClearColor(float color, float alpha){
        setClearColor(color, color, color, alpha);}
    protected final void setClearColor(float color){
        setClearColor(color, color, color, 1f);}

    private void applyClearColor() {
        glClearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3]);
    }

    // The 2D cameras placed for the frame (their frame hook: the camera that follows), and those whose rounding
    // follows the scale mode of the window (EPixelSnap.AUTO) write their view again when the mode changed: the
    // renderers read the matrix itself, not Camera.getView()
    private void refreshCameras() {
        for (Camera camera : cameras.list())
            PrepareFrame(camera);
        if (screen2DCamera != null)
            screen2DCamera.prepareFrame();
    }

    private static void PrepareFrame(Camera camera) {
        if (camera instanceof Camera2D)
            ((Camera2D) camera).prepareFrame();
        else
            camera.getView();
    }

    /**
     * Hook called when the scene is set, before init: the batches (resources/batch files) the scene needs, loaded
     * before launch and kept while a scene needs them. {@link #args()} is known: the arguments of the scene may choose
     * them. Asked once each time the scene is set, and once when it is preloaded.
     */
    protected String[] getInvolvedBatch(){
        return new String[]{};
    }

    /**
     * Hook called before each writing of the save played ({@code engine().saves()}), at the exit of the game too: put
     * in it what lives only in the scene (the position of the player). From the end of launch() to the end of unload(),
     * whose own writes call it too. If it throws, nothing is written. No need to call super.
     */
    public void onSaving(GameSave save) {}

    /**
     * Hook called when the scene is left, only if launch() was called: release what launch() created. Call
     * super.unload() (it unloads the virtual scene and the added objects). The scene can be left while it is still
     * loading: then only release() is called.
     */
    @Override
    public void unload() {
        if (lighting2D != null) {
            BatchAccess.drawBatch().setLight(batch2D(), null);
            LightAccess.lighting().release(lighting2D);
            lighting2D = null;
        }
        if (cutout2D != null) {
            BatchAccess.drawBatch().setCutout(batch2D(), null);
            CutoutAccess.cutout().release(cutout2D);
            cutout2D = null;
        }
        if (screenEffects2D != null) {
            ScreenEffectAccess.effects().release(screenEffects2D);
            screenEffects2D = null;
        }
        if (scRenderer != null && !surfaceGiven)
            scRenderer.unload();
        if (debugDraw != null)
            DebugAccess.debugDraw2D().delete(debugDraw);

        // An object added as updatable and displayable is unloaded once (it would release its GL elements twice)
        Set<Object> unloaded = Collections.newSetFromMap(new IdentityHashMap<>());
        for (IUpdatable updatable : updatables) {
            if (unloaded.add(updatable))
                updatable.unload();
        }

        for (IDisplayable displayable : displayables) {
            if (unloaded.add(displayable))
                displayable.unload();
        }
    }

    /**
     * Hook called when the scene is left, after unload(), launched or not: release what init() created
     * (resources added or referenced by the scene). No need to call super.
     */
    public void release() {}

    // lastImage: receives the image the window shows, null when no scene follows
    final void unloadByManager(LastImage lastImage) {
        try (Views.Scope ignored = Views.enter(this)) {
            // The code of the scene draws in its window: its OpenGL context is the current one
            mainContext.getWindow().bindWindow();
            // Before any code of the game but its screens, that of its windows included: nothing asked by the scene
            // runs any more
            closeScheduled();
            // The windows and the commands of this scene go with it
            engine.commands().removeOwnedBy(CommandOwner.Of(this, "scene"));
            mainContext.getContext().closeWindowsOpenedBy(this);
            mainContext.getWindow().bindWindow();

            this.lastImage = lastImage;
            if (lastImage != null)
                giveSurface(lastImage);
            if (loadingScene != null)
                leaveLoadingScene();

            if (launched)
                unload();
            savable = false;

            release();
        }
    }
}
