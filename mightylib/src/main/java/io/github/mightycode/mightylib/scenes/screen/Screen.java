package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.graphics.debug.internal.DebugAccess;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.Batches2D;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.Direction;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A screen over a scene: a pause, a confirmation, an inventory. Open it with the stack of the scene
 * (Scene.screens().open); on top, it alone reads the inputs, and the game is paused while it is open unless
 * {@link #setPausesGame} says otherwise.
 *
 * <p>Extend it and override its hooks: getInvolvedBatch, launch (create the objects), update, display and unload. They
 * run with the screen as the current view. A screen opens once: make another one to open it again.
 */
public abstract class Screen implements IView {
    private enum EState { NEW, ASKED, OPEN, LEAVING, CLOSED }

    private static final String[] NO_BATCH = new String[0];
    // As the loading of a scene
    private static final long LOADING_WARNING_NANOS = 10_000_000_000L;

    static InputsAccess.ILayers Layers() { return InputsAccess.layers(); }

    // The code of the screen: it is the current view, and reads the inputs as the layer it is
    private static final class Running implements AutoCloseable {
        private final Screen screen;
        private final Views.Scope view;
        private final Object previousReader;

        Running(Screen screen) {
            this.screen = screen;
            view = Views.enter(screen);
            previousReader = Layers().setReader(screen.host().inputs(), screen);
        }

        @Override
        public void close() {
            Layers().setReader(screen.host().inputs(), previousReader);
            view.close();
        }
    }

    // Null: opened by the code, not by its name
    private Identifier identifier;
    // Null until it is opened; kept once closed: a task of the main thread it posted may still run
    private ScreenStack stack;
    private EState state = EState.NEW;
    // Those loaded for it, null before: unloaded with it, whatever getInvolvedBatch would answer then
    private String[] batches;
    private boolean launched;
    // The GL elements its launch asked for and that are not sent yet; null before it
    private Set<Object> awaited;
    // System.nanoTime of its opening
    private long loadingStart;
    private boolean loadingWarned;
    // Its resources and its GL elements are there: updated and drawn
    private boolean ready;
    private boolean covered;
    private boolean pausesGame = true;
    private boolean showsCursor = true;
    private boolean hidesBelow;
    private boolean closesOnBack = true;

    // Null: those of the window
    private IInputs inputs;
    // Names of sounds, null for none
    private String moveSound, validateSound, backSound;
    // Those reported as not found; null before the first one
    private Set<String> unknownSounds;
    // Made when it is first asked for
    private GUIGroup group;

    private Camera2D mainCamera, screenCamera;
    // Null: nothing between the screen and what is below
    private Color4f veilColor;
    private float veilSeconds;
    // The way from its place to the edge it slides from: a unit vector, y downwards; null for no slide
    private Vector2f slideWay;
    private float slideSeconds;
    private final ScreenTransition transition = new ScreenTransition();
    // The cameras are drawn away from their place
    private boolean offset;
    private final Vector2f center = new Vector2f();
    // Made at the launch, or when a color is first given after it
    private ScreenVeil veil;
    // Made at the first use
    private DrawBatch2D batch2D;
    private DebugDraw2D debugDraw;

    // ---- IView ----

    private IScreenHost host() {
        if (stack == null)
            throw new IllegalStateException(this + " is not open yet");

        return stack.host();
    }

    /** The engine of the scene, from the call to ScreenStack.open. */
    @Override
    public final Engine engine() { return host().view().engine(); }

    /** The window of the scene, from the call to ScreenStack.open. */
    @Override
    public final WindowContext context() { return host().view().context(); }

    /** The camera of a small world in the screen, in units of the game: its own, not the one of the scene. */
    @Override
    public final Camera2D camera2D() {
        if (mainCamera == null)
            throw noCamera();

        return mainCamera;
    }

    /**
     * The camera of the screen, by default that of the interface it makes: the virtual size of the window, 1 pixel per
     * unit, its origin at the top left. Exists from launch() on.
     */
    @Override
    public final Camera2D screenCamera2D() {
        if (screenCamera == null)
            throw noCamera();

        return screenCamera;
    }

    private IllegalStateException noCamera() {
        return new IllegalStateException("The cameras of " + this + " exist from launch() on");
    }

    /** The one of the scene: it is drawn on the same surface. */
    @Override
    public final ERenderColorSpace colorSpace() { return host().view().colorSpace(); }

    /** The 2D batch of the screen: its draws are over those of the scene and of the screens below. */
    @Override
    public final DrawBatch2D batch2D() {
        if (batch2D == null)
            batch2D = Batches2D.of(engine()).createBatch(getClass().getSimpleName());
        return batch2D;
    }

    /** The debug drawings of the screen, over everything at the resolution of the window; dropped when it closes. */
    @Override
    public final DebugDraw2D debugDraw() {
        if (debugDraw == null)
            debugDraw = DebugAccess.debugDraw2D().create(engine().debugDraws(), this, getClass().getSimpleName());
        return debugDraw;
    }

    @Override
    public final Camera3D camera3D() {
        throw new IllegalStateException("A screen draws in 2D, it has no 3D camera");
    }

    // ---- Interface ----

    /**
     * The elements of interface of the screen: updated before update, drawn over display and unloaded by the screen.
     * Its selection is kept while another screen covers it. Its back action is {@link #back}. Exists from launch() on.
     */
    public final GUIGroup group() {
        if (!launched)
            throw new IllegalStateException("The group of " + this + " exists from launch() on");

        if (group == null) {
            try (Running ignored = new Running(this)) {
                group = new GUIGroup(context()).onBack(this::goBackByInput);
                if (inputs != null)
                    group.setInputs(inputs);
                group.setMoveSound(moveSound()).setValidateSound(validateSound());
                // Inactive first: made active, it looks at what is held (the press that opened the screen)
                group.setActive(false);
                group.setActive(!covered && isOpen());
            }
        }
        return group;
    }

    /**
     * Who drives the screen: everyone by default, or one player (scene.inputs().player(1)). It is for its group and for
     * the action that goes back; the mouse still selects ({@link GUIGroup#setMouse}). Give it before the opening, or in
     * launch.
     */
    public final Screen setInputs(IInputs inputs) {
        this.inputs = Objects.requireNonNull(inputs, "inputs");
        if (group != null)
            group.setInputs(inputs);
        return this;
    }

    /**
     * The inputs of who drives the screen, for the actions it reads itself in update: those given to {@link #setInputs},
     * else those of its window, as {@link #inputs}, which are always the ones of everyone.
     * @throws IllegalStateException without inputs given, before the screen is opened
     */
    public final IInputs drivers() { return inputs != null ? inputs : host().inputs(); }

    // ---- Sounds ----

    /**
     * The sound played when the selection of the screen moves, by the name of its resource, null for none (the default).
     * A batch of the scene or of the screen loads it; a name that is not found is reported, and nothing is played. Give
     * it before the opening, or in launch.
     */
    public Screen setMoveSound(String name) {
        moveSound = name;
        if (group != null)
            group.setMoveSound(moveSound());
        return this;
    }

    /**
     * The sound played when an element or an entry of the screen is validated, also one that closes it; given as the one
     * of {@link #setMoveSound}.
     */
    public Screen setValidateSound(String name) {
        validateSound = name;
        if (group != null)
            group.setValidateSound(validateSound());
        return this;
    }

    /**
     * The sound played when the player goes back by an action ({@link #back}), not by a button of the screen, which has
     * the one of a validation; given as the one of {@link #setMoveSound}. None while the screen loads, nor when it does
     * not close on back ({@link #setClosesOnBack}).
     */
    public Screen setBackSound(String name) {
        backSound = name;
        return this;
    }

    // Null for none, or for one that is not found
    final SoundData moveSound() { return findSound(moveSound); }

    final SoundData validateSound() { return findSound(validateSound); }

    private SoundData findSound(String name) {
        if (name == null)
            return null;

        SoundData sound = host().findSound(name);
        if (sound == null) {
            if (unknownSounds == null)
                unknownSounds = new HashSet<>();
            if (unknownSounds.add(name))
                Logger.Warn(Logger.CATEGORY_SOUND, "No sound \"" + name + "\" for the " + this);
        }
        return sound;
    }

    // A move of the selection made by the code, on an action of the player
    final void playMoveSound() { play(moveSound()); }

    // A validation that is not one of an element nor of an entry
    final void playValidateSound() { play(validateSound()); }

    private void play(SoundData sound) {
        if (sound != null)
            host().playSound(sound);
    }

    // To a screen this one opens
    final <S extends Screen> S giveSounds(S opened) {
        opened.setMoveSound(moveSound).setValidateSound(validateSound).setBackSound(backSound);
        return opened;
    }

    // ---- State ----

    /** The stack that opens it: to open a confirmation over it. Null before it is opened. */
    public final ScreenStack stack() { return stack; }

    /** The one it was opened by ({@link ScreenStack#open(Identifier)}); null when the code made it. */
    public final Identifier identifier() { return identifier; }

    final void setIdentifier(Identifier identifier) { this.identifier = identifier; }

    /** Whether it is open, on top or not, loaded or not; false while its opening or after its closing. */
    public final boolean isOpen() { return state == EState.OPEN; }

    /** Whether its launch was called: its resources are loaded and its cameras exist. */
    public final boolean isLaunched() { return launched; }

    /** Closes it at the end of the tick (ScreenStack.close). */
    public final void close() {
        host();
        stack.close(this);
    }

    /**
     * Whether the time of the game is paused while the screen is open, on top or not: true by default. It can change
     * while it is open.
     */
    public final Screen setPausesGame(boolean pausesGame) {
        this.pausesGame = pausesGame;
        if (isOpen())
            stack.refreshPause();
        return this;
    }

    public final boolean isPausingGame() { return pausesGame; }

    /**
     * Whether the cursor of the mouse is shown while the screen is on top, even in a game that hides it
     * ({@link io.github.mightycode.mightylib.inputs.MouseManager#setCursor}): true by default. The game finds it as it
     * left it once the screens are closed. It can change while it is open.
     */
    public final Screen setShowsCursor(boolean showsCursor) {
        this.showsCursor = showsCursor;
        if (isOpen())
            stack.refreshCursor();
        return this;
    }

    public final boolean isShowingCursor() { return showsCursor; }

    /**
     * Whether the screens below are not drawn while it is open (options over a pause): false by default. The scene
     * always is.
     */
    public final Screen setHidesBelow(boolean hidesBelow) {
        this.hidesBelow = hidesBelow;
        return this;
    }

    public final boolean isHidingBelow() { return hidesBelow; }

    /**
     * The color drawn between the screen and what is below, over the whole virtual screen (copied): (0, 0, 0, 0.6)
     * darkens the scene. Null for none, the default. At once: see the other setVeil for a fade.
     */
    public final Screen setVeil(Color4f color) { return setVeil(color, 0); }

    /**
     * A veil that comes and goes in this time, in real seconds: the inputs and the pause change at once, a screen that
     * closes is drawn until its veil is gone. It covers the whole virtual screen, a slide does not move it.
     */
    public final Screen setVeil(Color4f color, float seconds) {
        CheckSeconds(seconds);
        veilColor = color == null ? null : color.copy();
        veilSeconds = seconds;
        makeVeil();
        return this;
    }

    /**
     * Makes the screen come from this edge or corner when it opens, and go back to it when it closes, in this time in
     * real seconds; null for no slide, the default. It is only drawn so: the inputs and the pause change at once, a
     * screen that closes is no longer updated, and is unloaded once it is out.
     */
    public final Screen setSlide(EDirection from, float seconds) {
        CheckSeconds(seconds);
        if (from == EDirection.None || from == EDirection.Undef)
            throw new IllegalArgumentException("A screen slides from an edge or a corner, not from " + from);

        slideWay = from == null ? null : Direction.DirectionToNormalizedVector(from);
        slideSeconds = from == null ? 0 : seconds;
        return this;
    }

    private static void CheckSeconds(float seconds) {
        if (!(seconds >= 0))
            throw new IllegalArgumentException("A transition of " + seconds + " seconds");
    }

    // Without color, nothing to wait for
    private float veilSeconds() { return veilColor == null ? 0 : veilSeconds; }

    // Before the display: its GL element is waited for with those of launch
    private void makeVeil() {
        if (veilColor == null || veil != null || !launched || !isOpen())
            return;

        try (Running ignored = new Running(this)) {
            veil = new ScreenVeil(host().createCamera(false));
        }
    }

    /** Whether {@link #back} closes it: true by default; false for a question that must be answered. */
    public final Screen setClosesOnBack(boolean closesOnBack) {
        this.closesOnBack = closesOnBack;
        return this;
    }

    public final boolean isClosingOnBack() { return closesOnBack; }

    @Override
    public String toString() { return "screen " + getClass().getSimpleName(); }

    // ---- Hooks ----

    /**
     * Hook called when the screen opens, before launch: the batches (resources/batch files) it needs, kept loaded until
     * it closes; the scene may hold the same ones. None by default. While they load, the screen has the inputs and
     * pauses the game but is not drawn.
     */
    protected String[] getInvolvedBatch() { return NO_BATCH; }

    /** Hook called once its batches are loaded: create the renderers and the elements of interface here. */
    protected void launch() {}

    /**
     * Hook called at each tick while the screen is on top, once it is loaded, after its group; it reads the inputs.
     */
    protected void update() {}

    /**
     * Hook called when the player goes back ({@link MenuActions#BACK}: Escape, the east button; also Start for a pause,
     * {@link ScreenStack#openPause}) while the screen is on top: closes it, unless {@link #setClosesOnBack} says otherwise.
     * Override it to ask for a confirmation. Not called while the screen loads: going back then closes it.
     */
    protected void back() {
        if (closesOnBack)
            close();
    }

    /**
     * Hook called at each frame once it is loaded, covered or not: draw over the scene and the screens below, on the
     * virtual surface of the scene, without clearing it. The group is drawn over it.
     */
    protected void display() {}

    /**
     * Hook called when the screen closes, once its slide and its veil are over, or when its scene is left, only if launch
     * was called: release what launch created; the group and its elements already are.
     */
    protected void unload() {}

    /** Hook called when another screen opens over it: it is no longer updated. */
    protected void onCovered() {}

    /** Hook called when the screens over it are closed: it is on top again. */
    protected void onUncovered() {}

    // ---- Run by the stack ----

    void ask(ScreenStack asking) {
        if (state != EState.NEW)
            throw new IllegalStateException(this + " was already opened: make another one to open it again");

        stack = asking;
        state = EState.ASKED;
    }

    // Asked, and never opened: the scene is left
    void abandon() { state = EState.CLOSED; }

    void opened() { state = EState.OPEN; }

    void closed() { state = EState.CLOSED; }

    boolean isClosed() { return state == EState.LEAVING || state == EState.CLOSED; }

    // Its loading, at each tick until it is ready: its batches, then the GL elements its launch asked for. Never what
    // the others load: without batch, a pause opens at once whatever the scene is loading
    void advance() {
        if (ready)
            return;

        if (batches == null) {
            loadingStart = System.nanoTime();
            try (Running ignored = new Running(this)) {
                batches = getInvolvedBatch().clone();
            }
            for (String batch : batches)
                host().loadBatch(batch);
        }
        if (!launched) {
            if (!areItsBatchesReady()) {
                warnIfLoadingIsLong();
                return;
            }

            launched = true;
            Map<Object, Integer> waitingBefore = host().waitingElements();
            mainCamera = host().createCamera(true);
            screenCamera = host().createCamera(false);
            makeVeil();
            try (Running ignored = new Running(this)) {
                launch();
                // Covered while it was loading
                if (covered)
                    onCovered();
            } finally {
                awaited = elementsAskedSince(waitingBefore);
            }
        }
        ready = areItsElementsLoaded();
        if (ready)
            transition.open(veilSeconds(), slideSeconds);
        else
            warnIfLoadingIsLong();
    }

    private boolean areItsBatchesReady() {
        for (String batch : batches) {
            if (!host().isBatchReady(batch))
                return false;
        }
        return true;
    }

    // New ones, or one more reference to one that already waited
    private Set<Object> elementsAskedSince(Map<Object, Integer> before) {
        Set<Object> asked = new HashSet<>();
        host().waitingElements().forEach((element, references) -> {
            if (references > before.getOrDefault(element, 0))
                asked.add(element);
        });
        return asked;
    }

    private boolean areItsElementsLoaded() {
        if (!awaited.isEmpty())
            awaited.retainAll(host().waitingElements().keySet());
        return awaited.isEmpty();
    }

    // It has the inputs and nothing of it is seen: say why
    private void warnIfLoadingIsLong() {
        if (!loadingWarned && System.nanoTime() - loadingStart > LOADING_WARNING_NANOS) {
            loadingWarned = true;
            Logger.Warn(Logger.CATEGORY_SCENES, this + " is open and still waits for "
                    + (launched ? "GL elements: " + awaited : "its batches: " + String.join(", ", batches)));
        }
    }

    // Once a tick. False once it is closed and out: nothing is left to draw
    boolean moveTransition(float seconds) {
        if (ready)
            transition.move(seconds, veilSeconds(), slideSeconds);
        return state != EState.LEAVING || !transition.isOver();
    }

    // It is closed: true when it is still to be drawn, going away, and released only then
    boolean leave() {
        if (!ready)
            return false;

        transition.leave(veilSeconds(), slideSeconds);
        if (transition.isOver())
            return false;

        state = EState.LEAVING;
        try (Running ignored = new Running(this)) {
            host().closeWindowsOf(this);
            // An element may hold the focus of the inputs
            if (group != null)
                group.setActive(false);
        }
        return true;
    }

    // Opened as a pause (ScreenStack.openPause): the action that opens it goes back from it too
    private boolean pauseScreen;

    void setPauseScreen() { pauseScreen = true; }

    boolean isPauseScreen() { return pauseScreen; }

    // Whether its player asks for the pause of the scene; the key that also goes back from the screen only does that
    boolean isPauseAsked() {
        try (Running ignored = new Running(this)) {
            return drivers().inputPressed(MenuActions.PAUSE) && !drivers().inputPressed(MenuActions.BACK);
        }
    }

    // Not seen yet, it would hold the inputs without a way out: going back closes it, without its code, not launched
    private void updateWhileLoading() {
        if (closesOnBack && (drivers().inputPressed(MenuActions.BACK)
                || pauseScreen && drivers().inputPressed(MenuActions.PAUSE)))
            close();
    }

    // The player goes back by an action, the screen being loaded
    private void goBackByInput() {
        if (closesOnBack)
            play(findSound(backSound));
        back();
    }

    void updateByStack() {
        if (!ready) {
            try (Running ignored = new Running(this)) {
                updateWhileLoading();
            }
            return;
        }

        try (Running ignored = new Running(this)) {
            // The drawings of one frame asked by the previous tick are replaced by those of this one
            if (debugDraw != null)
                DebugAccess.debugDraw2D().updateStarted(debugDraw);
            // Read before the group, which may take or give back the inputs. The same key may be both actions: the group
            // then goes back once, or not at all when an element of it uses the key
            boolean pauseAgain = pauseScreen && drivers().inputPressed(MenuActions.PAUSE)
                    && !drivers().inputPressed(MenuActions.BACK);
            if (pauseAgain)
                goBackByInput();
            if (group != null)
                group.update();
            else if (drivers().inputPressed(MenuActions.BACK))
                goBackByInput();
            update();
        }
    }

    boolean isReady() { return ready; }

    // Not while it loads, comes or goes: the ones below stay seen until it is there
    boolean hidesNow() { return hidesBelow && ready && isOpen() && transition.isOver(); }

    void displayByStack() {
        if (!ready)
            return;

        try (Running ignored = new Running(this)) {
            float fraction = host().tickFraction();
            placeCameras(1 - transition.slide(fraction));
            if (veil != null && veilColor != null)
                veil.display(veilColor, transition.veil(fraction));
            // Out already, its veil still going away
            if (transition.slide(fraction) > 0) {
                display();
                if (group != null)
                    group.display();
            }
            // Sent before the next screen draws; a rectangle it limited its draws to is not for the others
            GLContext.FlushCurrentDraws(GLContext.CAUSE_SCISSOR);
            GLContext.currentState().disableScissor();
        }
    }

    // Drawn away from their place by this part of the screen; it stays until the next frame: the mouse, which goes
    // through the camera, follows
    private void placeCameras(float away) {
        if (offset) {
            mainCamera.clearDrawnPosition();
            screenCamera.clearDrawnPosition();
        }
        mainCamera.prepareFrame();
        screenCamera.prepareFrame();
        offset = slideWay != null && away > 0;
        if (offset) {
            moveAway(mainCamera, away);
            moveAway(screenCamera, away);
        }
    }

    // The view goes the other way for the screen to go this way
    private void moveAway(Camera2D camera, float part) {
        camera.getDrawnViewCenter(center);
        camera.setDrawnViewCenter(center.x - slideWay.x * part * camera.getViewWidth(),
                center.y - slideWay.y * part * camera.getViewHeight());
    }

    void endFrame() {
        // Its cameras only exist from its launch on
        if (!ready || debugDraw == null && batch2D == null)
            return;

        try (Running ignored = new Running(this)) {
            if (debugDraw != null)
                DebugAccess.debugDraw2D().drawFrame(debugDraw, batch2D());
            if (batch2D != null)
                BatchAccess.drawBatch().endView(batch2D);
        }
    }

    void cover() {
        covered = true;
        if (launched) {
            try (Running ignored = new Running(this)) {
                if (group != null)
                    group.setActive(false);
                onCovered();
            }
        }
    }

    void uncover() {
        covered = false;
        if (launched) {
            try (Running ignored = new Running(this)) {
                // It has the inputs again: the group sees what is held
                if (group != null)
                    group.setActive(true);
                onUncovered();
            }
        }
    }

    // It is closed: what it holds is given back, even when its unload throws
    void release() {
        state = EState.CLOSED;
        try (Running ignored = new Running(this)) {
            host().closeWindowsOf(this);
            if (group != null)
                group.unload();
            if (launched)
                unload();
        } finally {
            if (veil != null)
                veil.unload();
            if (debugDraw != null)
                DebugAccess.debugDraw2D().delete(debugDraw);
            if (batches != null) {
                stack.giveBack(batches);
                batches = NO_BATCH;
            }
        }
    }
}
