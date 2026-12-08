package io.github.mightycode.mightylib.tweaks.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

/** The access of the engine to the package-private members of the tweaks (AccessSlot). */
public final class TweaksAccess {
    private TweaksAccess() {}

    public interface ITweaksAccess {
        // Debug mode, at the start of the engine: reads tweaks.txt of the player folder, applies its values to the
        // tweaks declared, keeps the others for their declaration, then follows the changes of the engine
        void openFile(Engine engine, PlayerData playerData);

        // At the shutdown: the values of the file never declared are reported; the file is no more followed
        void closeFile(Engine engine);

        // The content of the file of the changes ("" without value), null when the engine has none (release mode)
        String fileText(Engine engine);

        // The absolute path of the file of the changes, null when the engine has none
        String filePath(Engine engine);

        // The debug window of the tweaks opened, or brought to the front when open; the message of the command
        // (main thread of the engine, which has a window)
        String openWindow(Engine engine);
    }

    private static final AccessSlot<ITweaksAccess> TWEAKS = new AccessSlot<>(Tweaks.class);

    public static ITweaksAccess tweaks() { return TWEAKS.get(); }

    public static void setTweaks(ITweaksAccess access) { TWEAKS.set(access); }
}
