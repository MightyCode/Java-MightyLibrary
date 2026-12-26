package io.github.mightycode.mightylib.options.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.OptionDeclaration;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

import java.util.List;

/** The access of the engine to the package-private members of the options (AccessSlot). */
public final class OptionsAccess {
    private OptionsAccess() {}

    public interface IOptionsAccess {
        // The options of an engine with the values of the player, read at once from the files of its folder; strict: an
        // effect that fails stops the engine
        EngineOptions create(Engine engine, List<OptionDeclaration<?>> declarations, PlayerData playerData,
                             boolean strict);

        // The values kept are checked against the choices of the machine, then the first call of the effects, in the
        // order of the registrations. Once the window is open
        void applyEffects(EngineOptions options);
    }

    private static final AccessSlot<IOptionsAccess> OPTIONS = new AccessSlot<>(EngineOptions.class);

    public static IOptionsAccess options() { return OPTIONS.get(); }

    public static void setOptions(IOptionsAccess access) { OPTIONS.set(access); }
}
