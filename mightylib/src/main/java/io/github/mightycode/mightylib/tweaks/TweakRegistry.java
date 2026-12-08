package io.github.mightycode.mightylib.tweaks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

// The global tweaks of the process, in their order of declaration: a declaration is common to the process (a static
// field of the game), its values are kept by each engine. Any thread
final class TweakRegistry {
    private static final Object LOCK = new Object();
    private static final List<Tweak<?>> GLOBALS = new ArrayList<>();
    private static final Map<String, Tweak<?>> BY_ID = new HashMap<>();

    private TweakRegistry() {}

    // Declares a global tweak made by create from its key; an identifier already declared is refused
    static <T extends Tweak<?>> T Declare(String id, Function<TweakKey, T> create) {
        String site = TweakKey.CaptureSite();
        synchronized (LOCK) {
            Tweak<?> declared = BY_ID.get(id);
            if (declared != null)
                throw new IllegalStateException("The tweak " + id + " is already declared"
                        + (declared.site() != null ? " at " + declared.site() : "")
                        + ": one declaration by identifier (a static field)");

            T tweak = create.apply(new TweakKey(id, GLOBALS.size(), site));
            GLOBALS.add(tweak);
            BY_ID.put(id, tweak);
            return tweak;
        }
    }

    static List<Tweak<?>> Globals() {
        synchronized (LOCK) {
            return new ArrayList<>(GLOBALS);
        }
    }

    static Tweak<?> Find(String id) {
        synchronized (LOCK) {
            return BY_ID.get(id);
        }
    }
}
