package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.Objects;

/**
 * An action of the game run on demand by the debug tools (respawn, reload the level, freeze): declared in the group of
 * its object ({@link TweakGroup#button}), pressed by the command {@code tweak press} or the debug window. The action
 * runs on the main thread of the engine of its group, while the group is listed (a button of a closed group does
 * nothing), in the view that was current when the button was declared: its scene, whatever window or command presses
 * it, so that the action may make the renderers of its scene.
 */
public final class TweakButton implements ITweakEntry {
    private final String id;
    private final String name;
    private final TweakGroup group;
    private final String site;
    private final Runnable action;
    // The view current at the declaration, entered by the action; null: the view of the caller
    private final IView view;
    private volatile String description = "";
    private volatile String lastFailure;

    TweakButton(String id, TweakGroup group, String site, Runnable action) {
        this.id = id;
        this.name = Tweak.LastPart(id);
        this.group = group;
        this.site = site;
        this.action = Objects.requireNonNull(action, "action");
        this.view = Views.currentOrNull();
    }

    /** The identifier, {@code group.name}. */
    @Override
    public String id() {
        return id;
    }

    @Override
    public String name() {
        return name;
    }

    /** {@link ETweakEntryKind#BUTTON}. */
    @Override
    public ETweakEntryKind kind() {
        return ETweakEntryKind.BUTTON;
    }

    @Override
    public TweakGroup group() {
        return group;
    }

    @Override
    public String description() {
        return description;
    }

    @Override
    public String site() {
        return site;
    }

    /** Sets the description shown by the command {@code tweak} and the debug window. */
    public TweakButton describe(String description) {
        this.description = Objects.requireNonNull(description, "description");
        return this;
    }

    /**
     * Runs the action on the main thread of the engine of the group, in the view current at the declaration: at once
     * when called there, else at its next frame. An exception of the action is reported as an ERROR, its message kept
     * by {@link #lastFailure()}, and the game goes on.
     * @return false when nothing ran: the group is closed (or was never listed), or the action ran here and threw
     */
    public boolean press() {
        Engine engine = group.engine();
        if (engine == null)
            return false;
        if (!engine.mainThread().isCurrent()) {
            // Closed before its frame: nothing
            engine.mainThread().execute(() -> {
                if (group.isListed())
                    run();
            });
            return true;
        }
        return run();
    }

    /** The message of the exception of the last press, {@code null} when it succeeded or the button was never pressed. */
    public String lastFailure() {
        return lastFailure;
    }

    private boolean run() {
        try {
            if (view == null) {
                action.run();
            } else {
                try (Views.Scope ignored = Views.enter(view)) {
                    action.run();
                }
            }
            lastFailure = null;
            return true;
        } catch (RuntimeException e) {
            lastFailure = e.getClass().getSimpleName() + (e.getMessage() != null ? ": " + e.getMessage() : "");
            Logger.Error(Logger.CATEGORY_TWEAKS, "The action of the button " + id + " failed", e);
            return false;
        }
    }

    @Override
    public String toString() {
        return "TweakButton " + id;
    }
}
