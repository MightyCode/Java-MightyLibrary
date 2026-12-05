package io.github.mightycode.mightylib.sounds.internal;

import io.github.mightycode.mightylib.sounds.OpenALSoundService;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

/** The access of the engine to the package-private members of the package sounds (AccessSlot). */
public final class SoundAccess {
    private SoundAccess() {}

    public interface IOpenALAccess {
        // The OpenAL context of the service becomes the one of the current thread (ALC_EXT_thread_local_context);
        // returns the service of the thread before it, null for none. Null or a service of the process-wide context
        // (without the extension): nothing changes
        OpenALSoundService enter(OpenALSoundService service);

        // Back to the service returned by enter (null: no context on the thread; a terminated one counts as null)
        void restore(OpenALSoundService previous);
    }

    private static final AccessSlot<IOpenALAccess> OPENAL = new AccessSlot<>(OpenALSoundService.class);

    public static IOpenALAccess openAL() { return OPENAL.get(); }

    public static void setOpenAL(IOpenALAccess access) { OPENAL.set(access); }
}
