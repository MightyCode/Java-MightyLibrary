package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.utils.Logger;

/*
 * Keeps a device on the default sound output of the system: another default output, or the loss of the one in use, opens
 * the device again on the default one, at most once per tick. The sounds the change cut start again from their position
 * (SoundService). Main thread of the engine.
 */
final class OutputFollower {
    // The device: OpenAL, or a fake in the tests
    interface IOutput {
        boolean isConnected();

        /** Whether the device can move to another output (ALC_SOFT_reopen_device). */
        boolean canReopen();

        /** On the default output; false if it is refused: the device stays as it was. */
        boolean reopen();
    }

    // The loss of the output is also looked for without event, in seconds
    static final float CHECK_PERIOD = 1;

    private final IOutput output;
    // Null without events: only the loss is seen, and a lost output is tried again at each check
    private final OutputEvents.Flags events;
    private float sinceCheck;
    private boolean connected = true;
    // The last opening was refused: tried again at the next event, or check
    private boolean refused;

    OutputFollower(IOutput output, OutputEvents.Flags events) {
        this.output = output;
        this.events = events;
    }

    // Started without any output: already reported, the first one that comes is opened
    static OutputFollower WithoutOutput(IOutput output, OutputEvents.Flags events) {
        OutputFollower follower = new OutputFollower(output, events);
        follower.connected = false;
        follower.refused = true;
        return follower;
    }

    boolean isConnected() {
        return connected;
    }

    void update(float seconds) {
        boolean defaultChanged = events != null && events.takeDefaultOutput();
        boolean outputsChanged = events != null && events.takeOutputs();
        sinceCheck += seconds;
        if (!defaultChanged && !outputsChanged && sinceCheck < CHECK_PERIOD)
            return;

        sinceCheck = 0;
        boolean wasConnected = connected;
        connected = output.isConnected();
        boolean lost = wasConnected && !connected;
        if (!output.canReopen()) {
            if (lost)
                Logger.Warn(Logger.CATEGORY_SOUND, "The sound output is lost and OpenAL can't move to another one (no "
                        + "ALC_SOFT_reopen_device): no sound until the game starts again");
            return;
        }
        boolean missed = events == null && !connected;
        if (defaultChanged || lost || missed || (outputsChanged && (refused || !connected)))
            reopen();
    }

    private void reopen() {
        if (output.reopen()) {
            refused = false;
            connected = output.isConnected();
            Logger.Info(Logger.CATEGORY_SOUND, "The sound follows the default output of the system");
            return;
        }
        if (!refused)
            Logger.Warn(Logger.CATEGORY_SOUND, "The default sound output can't be opened"
                    + (connected ? ", the sound stays on the previous one" : ": no sound")
                    + (events == null ? "; tried again each second" : "; tried again when the outputs change"));
        refused = true;
    }
}
