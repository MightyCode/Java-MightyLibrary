package io.github.mightycode.mightylib.sounds;

import org.lwjgl.openal.SOFTSystemEventProc;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.lwjgl.openal.SOFTSystemEvents.*;

/*
 * The changes of the sound outputs of the system (ALC_SOFT_system_events): OpenAL has one callback for the process, set
 * with the first device and removed with the last one. It may run on a thread of the system, where no OpenAL function may
 * be called: it only raises the flags of every device, read by each one at its next tick.
 */
final class OutputEvents {
    // The OpenAL callback: replaced by a fake in the tests
    interface IHook {
        void install(IDispatcher dispatcher);

        void uninstall();
    }

    interface IDispatcher {
        /** @param defaultOutput the default output is another one; otherwise an output came or went */
        void changed(boolean defaultOutput);
    }

    static final IHook OPENAL = new IHook() {
        private final int[] types = {ALC_EVENT_TYPE_DEFAULT_DEVICE_CHANGED_SOFT, ALC_EVENT_TYPE_DEVICE_ADDED_SOFT,
                ALC_EVENT_TYPE_DEVICE_REMOVED_SOFT};
        private SOFTSystemEventProc callback;

        @Override
        public void install(IDispatcher dispatcher) {
            callback = SOFTSystemEventProc.create((type, deviceType, device, length, message, user) -> {
                if (deviceType == ALC_PLAYBACK_DEVICE_SOFT)
                    dispatcher.changed(type == ALC_EVENT_TYPE_DEFAULT_DEVICE_CHANGED_SOFT);
            });
            alcEventCallbackSOFT(callback, 0);
            alcEventControlSOFT(types, true);
        }

        @Override
        public void uninstall() {
            alcEventControlSOFT(types, false);
            // Once it returns, the callback does not run any more
            nalcEventCallbackSOFT(0, 0);
            callback.free();
            callback = null;
        }
    };

    static final OutputEvents PROCESS = new OutputEvents(OPENAL);

    /** What changed since the last look of a device. */
    static final class Flags {
        private final AtomicBoolean defaultOutput = new AtomicBoolean();
        private final AtomicBoolean outputs = new AtomicBoolean();

        // Any thread
        void changed(boolean ofDefault) {
            (ofDefault ? defaultOutput : outputs).set(true);
        }

        boolean takeDefaultOutput() {
            return defaultOutput.get() && defaultOutput.getAndSet(false);
        }

        boolean takeOutputs() {
            return outputs.get() && outputs.getAndSet(false);
        }
    }

    private final IHook hook;
    // Read by the callback, changed under the lock
    private final List<Flags> followers = new CopyOnWriteArrayList<>();

    OutputEvents(IHook hook) {
        this.hook = hook;
    }

    synchronized Flags follow() {
        Flags flags = new Flags();
        if (followers.isEmpty())
            hook.install(this::dispatch);
        followers.add(flags);
        return flags;
    }

    /** Nothing more for flags already given back. */
    synchronized void leave(Flags flags) {
        if (followers.remove(flags) && followers.isEmpty())
            hook.uninstall();
    }

    // Any thread
    private void dispatch(boolean defaultOutput) {
        for (Flags flags : followers)
            flags.changed(defaultOutput);
    }
}
