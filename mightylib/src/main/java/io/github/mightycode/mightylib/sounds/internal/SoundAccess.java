package io.github.mightycode.mightylib.sounds.internal;

import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.OpenALSoundDevice;
import io.github.mightycode.mightylib.sounds.SoundService;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

/** The access of the engine to the package-private members of the package sounds (AccessSlot). */
public final class SoundAccess {
    private SoundAccess() {}

    public interface IOpenALAccess {
        // The OpenAL context of the device becomes the one of the current thread (ALC_EXT_thread_local_context);
        // returns the device of the thread before it, null for none. Null or a device of the process-wide context
        // (without the extension): nothing changes
        OpenALSoundDevice enter(OpenALSoundDevice device);

        // Back to the device returned by enter (null: no context on the thread; a terminated one counts as null)
        void restore(OpenALSoundDevice previous);
    }

    public interface ISoundDrawAccess {
        // What the draw of its description multiplies the volume and the pitch of the sound by: 1 before the draw and
        // for a sound without description
        float drawnVolume(ISound sound);

        float drawnPitch(ISound sound);
    }

    private static final AccessSlot<IOpenALAccess> OPENAL = new AccessSlot<>(OpenALSoundDevice.class);
    private static final AccessSlot<ISoundDrawAccess> DRAW = new AccessSlot<>(SoundService.class);

    public static IOpenALAccess openAL() { return OPENAL.get(); }

    public static void setOpenAL(IOpenALAccess access) { OPENAL.set(access); }

    public static ISoundDrawAccess draw() { return DRAW.get(); }

    public static void setDraw(ISoundDrawAccess access) { DRAW.set(access); }
}
