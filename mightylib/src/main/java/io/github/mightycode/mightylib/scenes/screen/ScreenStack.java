package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.main.Context;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.internal.ScreensAccess;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Queue;
import java.util.function.Supplier;

/**
 * The screens open over a scene (Scene.screens): the last one opened is on top and alone reads the inputs, the scene
 * and the screens below see nothing until it closes.
 *
 * <p>Opening and closing are requests, applied in their order once a tick, after the update of the scene and of the
 * screen on top: the press that opens a screen never closes it at once. Asked before the scene is loaded, they wait
 * for it. The screens still open are closed when the scene is left; once another scene is asked, the closings wait for
 * that moment: the image that stays during the loading shows the screens as they were. Main thread of the engine.
 */
public final class ScreenStack {
    static {
        ScreensAccess.setStack(new ScreensAccess.IStackOfScene() {
            @Override
            public ScreenStack create(Scene scene) { return new ScreenStack(new SceneHost(scene)); }

            @Override
            public void update(ScreenStack stack) { stack.update(); }

            @Override
            public boolean isDrawn(ScreenStack stack) { return stack.isDrawn(); }

            @Override
            public void display(ScreenStack stack) { stack.display(); }

            @Override
            public void endFrame(ScreenStack stack) { stack.endFrame(); }

            @Override
            public void close(ScreenStack stack) { stack.leaveScene(); }

            @Override
            public void unloadBatches(ScreenStack stack) { stack.unloadBatches(); }

            @Override
            public void reopen(ScreenStack stack) {
                stack.left = false;
                stack.hadFocus = false;
                stack.focusLostHandled = false;
            }
        });
    }

    // Two hooks that open and close each other without end would hold the tick
    private static final int MAX_REQUESTS_PER_TICK = 1000;

    private static final class Request {
        // Null: every screen open when it is applied
        final Screen screen;
        final boolean opens;

        Request(Screen screen, boolean opens) {
            this.screen = screen;
            this.opens = opens;
        }
    }

    private final IScreenHost host;
    // The open ones, from the bottom to the top
    private final List<Screen> open = new ArrayList<>();
    // Those and the closed ones that are still going away, each at its place
    private final List<Screen> shown = new ArrayList<>();
    private final Queue<Request> requests = new ArrayDeque<>();
    // The closings kept for the next tick during applyRequests, empty otherwise
    private final List<Request> closingsKept = new ArrayList<>();
    // Those of the screens released, still loaded
    private final List<String> batchesToUnload = new ArrayList<>();
    private Screen top;
    // The name of the pause held, null while the stack holds none
    private Identifier heldPause;
    // The cursor is shown for the screen on top
    private boolean cursorShown;
    // The scene is left: nothing is opened any more
    private boolean left;

    // The pause of the scene, null without
    private Supplier<? extends Screen> pauseScreen;
    private boolean pausesOnFocusLost;
    // At the previous tick; false until the first one of the scene: a focus lost while it loads opens nothing
    private boolean hadFocus;
    // The one of its own for a player who is away, null without
    private Supplier<? extends Screen> focusLostScreen;
    // Once for each time they leave
    private boolean focusLostHandled;

    ScreenStack(IScreenHost host) {
        this.host = host;
    }

    IScreenHost host() { return host; }

    // ---- Requests ----

    /**
     * Opens the screen over the others at the end of the tick, and returns it. Nothing is opened for a scene that is
     * left.
     * @throws IllegalStateException if it was opened before: a screen opens once, make another one
     */
    public <T extends Screen> T open(T screen) {
        Objects.requireNonNull(screen, "screen");
        screen.ask(this);
        if (left)
            screen.abandon();
        else
            requests.add(new Request(screen, true));
        return screen;
    }

    /**
     * Opens the screen registered under this identifier (EngineRegistry.screens), as {@link #open(Screen)}, and
     * returns it.
     * @throws IllegalArgumentException if none is registered
     */
    public Screen open(Identifier identifier) { return open(host.registry().require(identifier).create()); }

    /**
     * Closes the screen at the end of the tick, on top or not; the ones over it stay. Nothing if it is closed already.
     * @throws IllegalArgumentException if it was not opened by this stack
     */
    public void close(Screen screen) {
        Objects.requireNonNull(screen, "screen");
        if (screen.stack() != this)
            throw new IllegalArgumentException(screen + " was not opened by this stack");
        if (!screen.isClosed())
            requests.add(new Request(screen, false));
    }

    /** Closes every screen at the end of the tick, those asked before this call included, from the top. */
    public void closeAll() {
        if (!left)
            requests.add(new Request(null, false));
    }

    // ---- Pause ----

    /**
     * The pause of the scene: a new screen of the factory is opened when the player asks for it
     * ({@link MenuActions#PAUSE}: Escape, Start), unless an open screen pauses the game already or is a pause, and the
     * same action goes back from it ({@link Screen#back}). The scene reads no key for it. None by default
     * ({@link #removePauseScreen}).
     *
     * <p>It opens over a screen that lets the game run ({@link Screen#setPausesGame}), which is on top again once the
     * pause is closed; a key that is also {@link MenuActions#BACK} (Escape) only goes back from that screen.
     */
    public ScreenStack setPauseScreen(Supplier<? extends Screen> factory) {
        pauseScreen = Objects.requireNonNull(factory, "factory");
        return this;
    }

    /** The scene opens no pause by itself any more; the one that is open stays. */
    public ScreenStack removePauseScreen() {
        pauseScreen = null;
        return this;
    }

    /**
     * The registered screen that is the pause of the scene ({@link #setPauseScreen(Supplier)}): a mod replaces it.
     * @throws IllegalArgumentException if none is registered under this identifier
     */
    public ScreenStack setPauseScreen(Identifier identifier) {
        return setPauseScreen(host.registry().require(identifier)::create);
    }

    /**
     * Whether the pause screen is also opened when the player leaves the windows of the game for another program
     * ({@link Context#isFocused}), unless an open screen pauses the game already or is a pause, or the scene is
     * loading: false by default. Coming back closes nothing.
     */
    public ScreenStack setPausesOnFocusLost(boolean pausesOnFocusLost) {
        this.pausesOnFocusLost = pausesOnFocusLost;
        hadFocus = false;
        return this;
    }

    public boolean isPausingOnFocusLost() { return pausesOnFocusLost; }

    /**
     * The pause opened when the player is away from the windows of the game ({@link Context#isFocused}), with or without
     * a pause of the scene: {@link MenuActions#PAUSE} never opens it, but goes back from it. For a moment when that
     * action means something else, a "ready" before a match.
     *
     * <p>Opened once for each time the player leaves, unless an open screen pauses the game already or is a pause; at
     * once if they are away already. Replaces {@link #setPausesOnFocusLost} while it is set. None by default
     * ({@link #removeFocusLostScreen}).
     */
    public ScreenStack setFocusLostScreen(Supplier<? extends Screen> factory) {
        focusLostScreen = Objects.requireNonNull(factory, "factory");
        return this;
    }

    /**
     * The registered screen opened when the player is away ({@link #setFocusLostScreen(Supplier)}): a mod replaces it.
     * @throws IllegalArgumentException if none is registered under this identifier
     */
    public ScreenStack setFocusLostScreen(Identifier identifier) {
        return setFocusLostScreen(host.registry().require(identifier)::create);
    }

    /** {@link #setPausesOnFocusLost} decides again when the player leaves; the screen that is open stays. */
    public ScreenStack removeFocusLostScreen() {
        focusLostScreen = null;
        return this;
    }

    /**
     * Opens the pause of the scene ({@link #setPauseScreen}) as the player would, at the end of the tick, and returns
     * it; null, and nothing is opened, when the scene has none or when a screen open or asked pauses the game already
     * or is a pause.
     */
    public Screen openPause() {
        if (left || pauseScreen == null || isPausedByAScreen())
            return null;
        return openPause(Objects.requireNonNull(pauseScreen.get(), "The factory of the pause screen gave null"));
    }

    /**
     * Opens a pause of its own, with the message of what happened (a gamepad unplugged): as {@link #open(Screen)}, and
     * {@link MenuActions#PAUSE} (Start) goes back from it as from the pause of the scene.
     * @throws IllegalStateException if it was opened before
     */
    public <T extends Screen> T openPause(T screen) {
        open(screen);
        screen.setPauseScreen();
        return screen;
    }

    // Read by the one that has the inputs, the scene when no screen is open, before the update of the screen on top: it
    // may close, or an element of it give the inputs back. A pause goes back by itself
    private boolean isPauseAsked() {
        if (pauseScreen == null || isPausedByAScreen())
            return false;
        return top == null ? host.inputs().inputPressed(MenuActions.PAUSE) : top.isPauseAsked();
    }

    // Before the changes of the tick are applied
    private void updatePause(boolean pauseAsked) {
        boolean focusLost = false;
        if (pausesOnFocusLost || focusLostScreen != null || focusLostHandled) {
            boolean focused = host.isFocused();
            focusLost = pausesOnFocusLost && hadFocus && !focused;
            hadFocus = focused;
            if (focused) {
                focusLostHandled = false;
            } else if (focusLostScreen != null) {
                focusLost = false;
                openFocusLostScreen();
            }
        }

        if (focusLost || pauseAsked)
            openPause();
    }

    // A screen that pauses the game meanwhile counts as the pause: nothing at its closing
    private void openFocusLostScreen() {
        if (focusLostHandled)
            return;
        focusLostHandled = true;
        if (!isPausedByAScreen())
            openPause(Objects.requireNonNull(focusLostScreen.get(), "The factory of the focus lost screen gave null"));
    }

    // Open or asked. A pause that lets the game run (played online) counts too: another one never opens over it
    private boolean isPausedByAScreen() {
        for (int i = 0; i < open.size(); ++i) {
            if (IsPause(open.get(i)))
                return true;
        }
        // Without iterator when there is none: at each tick
        if (requests.isEmpty())
            return false;
        for (Request request : requests) {
            if (request.opens && IsPause(request.screen))
                return true;
        }
        return false;
    }

    private static boolean IsPause(Screen screen) { return screen.isPausingGame() || screen.isPauseScreen(); }

    // ---- State ----

    /** The screen that reads the inputs, null when none is open. */
    public Screen top() {
        return top;
    }

    /** The open screens, from the bottom to the top: a copy. */
    public List<Screen> screens() {
        return List.copyOf(open);
    }

    /** Whether no screen is open: the scene reads the inputs. */
    public boolean isEmpty() {
        return top == null;
    }

    /** Whether the screen is open in this stack, on top or not; false while its opening is only asked. */
    public boolean isOpen(Screen screen) {
        return screen != null && screen.stack() == this && screen.isOpen();
    }

    // ---- Run by the scene ----

    void update() {
        try {
            // By index: a hook only asks for changes, the list does not move
            for (int i = 0; i < open.size(); ++i)
                open.get(i).advance();
            if (!shown.isEmpty())
                moveTransitions(host.realSeconds());
            boolean pauseAsked = isPauseAsked();
            if (top != null)
                top.updateByStack();
            updatePause(pauseAsked);
            applyRequests();
        } finally {
            unloadBatches();
        }
    }

    // Unloaded after what is opened next is loaded: a batch they share stays loaded, its GL elements are not sent again
    void giveBack(String[] batches) { Collections.addAll(batchesToUnload, batches); }

    private void unloadBatches() {
        for (int i = 0; i < batchesToUnload.size(); ++i)
            host.unloadBatch(batchesToUnload.get(i));
        batchesToUnload.clear();
    }

    private void moveTransitions(float seconds) {
        for (int i = shown.size() - 1; i >= 0; --i) {
            Screen screen = shown.get(i);
            if (!screen.moveTransition(seconds)) {
                shown.remove(i);
                screen.release();
            }
        }
    }

    private void applyRequests() {
        try {
            applyEachRequest();
        } finally {
            // Tested first: nothing allocated at a tick without any
            if (!closingsKept.isEmpty()) {
                requests.addAll(closingsKept);
                closingsKept.clear();
            }
        }
    }

    // What a hook asks meanwhile is applied in the same pass, after what was asked before
    private void applyEachRequest() {
        for (int applied = 0; !requests.isEmpty(); ++applied) {
            if (applied == MAX_REQUESTS_PER_TICK) {
                requests.clear();
                throw new IllegalStateException("More than " + MAX_REQUESTS_PER_TICK + " screens opened or closed in a "
                        + "tick: their hooks open and close each other without end");
            }

            Request request = requests.remove();
            // This frame is the last image of the scene, kept while the next one loads: leaving the scene closes the
            // screens after it. Applied at the next tick if the scene stays after all
            if (!request.opens && host.isSceneChangePending())
                closingsKept.add(request);
            else if (request.opens)
                applyOpening(request.screen);
            else if (request.screen == null)
                applyClosingOfAll(false);
            else if (request.screen.isOpen())
                applyClosing(request.screen);
        }
    }

    // The state first: a hook that throws leaves a stack that can still be closed
    private void applyOpening(Screen screen) {
        Screen covered = top;
        open.add(screen);
        shown.add(screen);
        screen.opened();
        topChanged();
        if (covered != null)
            covered.cover();
        // At once when it has nothing to load
        screen.advance();
    }

    private void applyClosing(Screen screen) {
        boolean wasTop = screen == top;
        remove(screen);
        topChanged();
        try {
            if (!screen.leave())
                release(screen);
        } finally {
            if (wasTop && top != null)
                top.uncover();
        }
    }

    // None is uncovered: those below close too. At once: without going away, those that already are included
    private void applyClosingOfAll(boolean atOnce) {
        List<Screen> closing = List.copyOf(atOnce ? shown : open);
        while (!open.isEmpty())
            remove(open.get(open.size() - 1));
        topChanged();
        releaseAll(closing, atOnce);
    }

    private void release(Screen screen) {
        shown.remove(screen);
        screen.release();
    }

    private void remove(Screen screen) {
        open.remove(screen);
        screen.closed();
    }

    // From the top. One that throws does not keep the others from giving back what they hold
    private void releaseAll(List<Screen> screens, boolean atOnce) {
        RuntimeException first = null;
        for (int i = screens.size() - 1; i >= 0; --i) {
            try {
                Screen screen = screens.get(i);
                if (atOnce || !screen.leave())
                    release(screen);
            } catch (RuntimeException e) {
                if (first == null)
                    first = e;
                else
                    first.addSuppressed(e);
            }
        }
        if (first != null)
            throw first;
    }

    private void leaveScene() {
        left = true;
        for (Request request : requests) {
            if (request.opens)
                request.screen.abandon();
        }
        requests.clear();
        if (!shown.isEmpty())
            applyClosingOfAll(true);
        // Asked by the unload of a screen
        requests.clear();
    }

    // ---- Drawing ----

    // The first one drawn: those below are hidden by it
    private int firstDrawn() {
        for (int i = shown.size() - 1; i > 0; --i) {
            if (shown.get(i).hidesNow())
                return i;
        }
        return 0;
    }

    private boolean isDrawn() {
        for (int i = firstDrawn(); i < shown.size(); ++i) {
            if (shown.get(i).isReady())
                return true;
        }
        return false;
    }

    private void display() {
        for (int i = firstDrawn(); i < shown.size(); ++i)
            shown.get(i).displayByStack();
    }

    private void endFrame() {
        for (int i = 0; i < shown.size(); ++i)
            shown.get(i).endFrame();
    }

    private void topChanged() {
        Screen now = open.isEmpty() ? null : open.get(open.size() - 1);
        if (now != top) {
            boolean closed = top != null && !open.contains(top);
            top = now;
            Screen.Layers().setTop(host.inputs(), now);
            // The button that closes is not one of the scene, nor of the screen below
            if (closed)
                Screen.Layers().hideHeld(host.inputs());
        }
        refreshPause();
        refreshCursor();
    }

    // The one that reads the mouse decides
    void refreshCursor() {
        boolean wanted = top != null && top.isShowingCursor();
        if (wanted != cursorShown) {
            cursorShown = wanted;
            host.showCursor(wanted);
        }
    }

    // One pause for the whole stack, held while an open screen asks for it. Never the one of someone else
    void refreshPause() {
        boolean wanted = false;
        for (int i = 0; i < open.size() && !wanted; ++i)
            wanted = open.get(i).isPausingGame();

        if (wanted && heldPause == null) {
            heldPause = host.pauseName();
            host.clock().pause(heldPause);
        } else if (!wanted && heldPause != null) {
            host.clock().resume(heldPause);
            heldPause = null;
        }
    }
}
