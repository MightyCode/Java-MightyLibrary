package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;

import java.util.Arrays;

// The values of the global tweaks changed in one engine: a slot by tweak number, null for the default. The slots are
// changed in place on the thread of the engine; the array is copied when a slot is added or dropped (rare: the first
// change, a reset), so that a slot made on another thread is published whole
final class EngineTweaks {
    private static final TweakValue[] NONE = new TweakValue[0];

    private volatile TweakValue[] slots = NONE;

    // The state of the engine, made at the first call (attachment of the engine: no allocation once made)
    static EngineTweaks of(Engine engine) {
        return MainAccess.engine().attachment(engine, EngineTweaks.class, EngineTweaks::new);
    }

    TweakValue slot(int index) {
        TweakValue[] current = slots;
        return index < current.length ? current[index] : null;
    }

    // The slot of the tweak, made as a copy of the default when the engine has none
    TweakValue writableSlot(int index, TweakValue defaultValue) {
        TweakValue slot = slot(index);
        if (slot != null)
            return slot;

        synchronized (this) {
            TweakValue[] current = slots;
            if (index < current.length && current[index] != null)
                return current[index];

            TweakValue[] grown = Arrays.copyOf(current, Math.max(current.length, index + 1));
            grown[index] = defaultValue.copy();
            slots = grown;
            return grown[index];
        }
    }

    synchronized void dropSlot(int index) {
        TweakValue[] current = slots;
        if (index >= current.length || current[index] == null)
            return;
        TweakValue[] copy = current.clone();
        copy[index] = null;
        slots = copy;
    }

    // After each change of a value of this engine (the file of the changes follows them)
    void changed(Tweak<?> tweak) {
        // The file of the changes comes with its step
    }
}
