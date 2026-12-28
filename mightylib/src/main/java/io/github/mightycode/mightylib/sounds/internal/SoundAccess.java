package io.github.mightycode.mightylib.sounds.internal;

import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.sounds.IMusicService;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundDevice;
import io.github.mightycode.mightylib.sounds.MusicService;
import io.github.mightycode.mightylib.sounds.OpenALSoundDevice;
import io.github.mightycode.mightylib.sounds.SoundService;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;
import org.json.JSONArray;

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

        // The default output, as OpenALSoundDevice.Open; without any, a device that opens it once there is one
        ISoundDevice openOrWait();
    }

    public interface IPlayedAccess {
        // What the draw of its description multiplies the volume and the pitch of the sound by: 1 before the draw and
        // for a sound without description
        float drawnVolume(ISound sound);

        float drawnPitch(ISound sound);

        // The file it plays: its own, the variant drawn, or the fallback; null while it waits for it
        SoundData source(ISound sound);

        // Nobody follows the sound any more, it finishes alone: it ends if its file is unloaded, instead of waiting for
        // it, until it is launched again. Nothing for the sound of a game
        void leaveAlone(ISound sound);
    }

    public interface IMusicAccess {
        // The musics heard, from the oldest: name, level, leaving, mix, and the volume of each layer now and asked for.
        // Null for the music service of a game
        JSONArray pieces(IMusicService music);
    }

    private static final AccessSlot<IOpenALAccess> OPENAL = new AccessSlot<>(OpenALSoundDevice.class);
    private static final AccessSlot<IPlayedAccess> PLAYED = new AccessSlot<>(SoundService.class);
    private static final AccessSlot<IMusicAccess> MUSIC = new AccessSlot<>(MusicService.class);

    public static IOpenALAccess openAL() { return OPENAL.get(); }

    public static void setOpenAL(IOpenALAccess access) { OPENAL.set(access); }

    public static IPlayedAccess played() { return PLAYED.get(); }

    public static void setPlayed(IPlayedAccess access) { PLAYED.set(access); }

    public static IMusicAccess music() { return MUSIC.get(); }

    public static void setMusic(IMusicAccess access) { MUSIC.set(access); }
}
