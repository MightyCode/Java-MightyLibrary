package io.github.mightycode.mightylib.options.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionDeclaration;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

import java.util.List;
import java.util.stream.Collectors;

/** The access of the engine to the package-private members of the options (AccessSlot). */
public final class OptionsAccess {
    private OptionsAccess() {}

    public interface IOptionsAccess {
        // The options of an engine with the values of the player, read at once from the files of its folder; order: all
        // of them as their page shows them, firstPages: the pages before the others; strict: an effect that fails stops
        // the engine. The forgotten ones start from their default, and are never written
        EngineOptions create(Engine engine, List<OptionDeclaration<?>> declarations, List<Identifier> order,
                             List<String> firstPages, PlayerData playerData, boolean strict,
                             List<Option<?>> forgotten);

        // Shown in the order of the registrations
        default EngineOptions create(Engine engine, List<OptionDeclaration<?>> declarations, PlayerData playerData,
                                     boolean strict) {
            List<Identifier> order = declarations.stream().map(declaration -> declaration.option().identifier())
                    .collect(Collectors.toList());
            return create(engine, declarations, order, List.of(), playerData, strict, List.of());
        }

        // The values kept are checked against the choices of the machine, then the first call of the effects, in the
        // order of the registrations. Once the window is open
        void applyEffects(EngineOptions options);

        // The real time of a tick, taken from the delay of the changes to confirm: they are undone at its end
        void tick(EngineOptions options, float realSeconds);
    }

    private static final AccessSlot<IOptionsAccess> OPTIONS = new AccessSlot<>(EngineOptions.class);

    public static IOptionsAccess options() { return OPTIONS.get(); }

    public static void setOptions(IOptionsAccess access) { OPTIONS.set(access); }
}
