package io.github.mightycode.mightylib.tweaks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

// The global tweaks of the process, in their order of declaration: a declaration is common to the process (a static
// field of the game), its values are kept by each engine. Any thread
final class TweakRegistry {
    private static final Object LOCK = new Object();
    private static final List<Tweak<?>> GLOBALS = new ArrayList<>();
    private static final Map<String, Tweak<?>> BY_ID = new HashMap<>();
    // The files of the changes of the engines running in debug mode: a global declared later takes its value there
    private static final List<TweakFile> FILES = new ArrayList<>();
    // Raised at each declaration: the debug tools build their tree again only when it moves
    private static final AtomicInteger VERSION = new AtomicInteger();

    private TweakRegistry() {}

    // Declares a global tweak made by create from its key; an identifier already declared is refused
    static <T extends Tweak<?>> T Declare(String id, Function<TweakKey, T> create) {
        String site = TweakKey.CaptureGlobalSite();
        synchronized (LOCK) {
            Tweak<?> declared = BY_ID.get(id);
            if (declared != null)
                throw new IllegalStateException("The tweak " + id + " is already declared"
                        + (declared.site() != null ? " at " + declared.site() : "")
                        + ": one declaration by identifier (a static field)");

            T tweak = create.apply(new TweakKey(id, GLOBALS.size(), site));
            GLOBALS.add(tweak);
            BY_ID.put(id, tweak);
            VERSION.incrementAndGet();
            // Just made: no listener to call yet
            for (TweakFile file : FILES)
                file.apply(tweak, true);
            return tweak;
        }
    }

    // A file read at the start of its engine: the globals already declared take its values, their listeners of that
    // engine called once the locks are released (a listener may declare, read or wait for another thread)
    static void Attach(TweakFile file) {
        List<Tweak<?>> applied = new ArrayList<>();
        synchronized (LOCK) {
            FILES.add(file);
            for (Tweak<?> tweak : GLOBALS) {
                if (file.apply(tweak, false))
                    applied.add(tweak);
            }
        }
        for (Tweak<?> tweak : applied)
            tweak.callListeners(file.engine());
    }

    // New bounds of a global: each file checks again the value it applied
    static void Recheck(Tweak<?> tweak) {
        List<TweakFile> files;
        synchronized (LOCK) {
            files = new ArrayList<>(FILES);
        }
        for (TweakFile file : files)
            file.recheck(tweak);
    }

    static void Detach(TweakFile file) {
        synchronized (LOCK) {
            FILES.remove(file);
        }
    }

    static List<Tweak<?>> Globals() {
        synchronized (LOCK) {
            return new ArrayList<>(GLOBALS);
        }
    }

    static int Version() {
        return VERSION.get();
    }

    static Tweak<?> Find(String id) {
        synchronized (LOCK) {
            return BY_ID.get(id);
        }
    }
}
