package io.github.mightycode.mightylib.scenes.internal;

import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scheduling.Phases;
import io.github.mightycode.mightylib.scheduling.Scheduler;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

import java.util.List;

/** The access of the engine to the package-private members of the scenes (AccessSlot). */
public final class ScenesAccess {
    private ScenesAccess() {}

    /** What the commands read of a scene, and the hook of its saves. */
    public interface ISceneState {
        /** The phases the scene made, in the order it made them: a copy. */
        List<Phases<?>> phasesOf(Scene scene);

        /** The scheduler of the scene, null when it asked for none. */
        Scheduler existingScheduler(Scene scene);

        /** Scene.onSaving, in the view of the scene; nothing before the end of its launch or after its unload. */
        void saving(Scene scene, GameSave save);
    }

    private static final AccessSlot<ISceneState> STATE = new AccessSlot<>(Scene.class);

    public static ISceneState state() { return STATE.get(); }

    public static void setState(ISceneState access) { STATE.set(access); }
}
