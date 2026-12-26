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
        // The options of an engine with the values of the player, read at once from the files of its folder
        EngineOptions create(Engine engine, List<OptionDeclaration<?>> declarations, PlayerData playerData);
    }

    private static final AccessSlot<IOptionsAccess> OPTIONS = new AccessSlot<>(EngineOptions.class);

    public static IOptionsAccess options() { return OPTIONS.get(); }

    public static void setOptions(IOptionsAccess access) { OPTIONS.set(access); }
}
