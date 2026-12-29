package io.github.mightycode.mightylib.replay;

import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

// A scene being recorded, or the last one that was
final class Take {
    // Hours of play: a tick takes some twenty bytes
    private static final int MAX_BYTES = 64 * 1024 * 1024;

    final ReplayHeader header;
    private final StateProbe probe;

    private final ByteArrayOutputStream tape = new ByteArrayOutputStream();
    private final DataOutputStream out = new DataOutputStream(tape);
    private final TapeTick tick = new TapeTick();
    private List<String> writtenNames = List.of();
    private byte[] start = {};

    // The devices of this tick and of the previous one, the same two objects again and again
    private InputsAccess.IDeviceFrame current = InputsAccess.devices().newFrame();
    private InputsAccess.IDeviceFrame previous = InputsAccess.devices().newFrame();
    // Between the inputs of a tick and its end
    private boolean inTick;
    private boolean shown;
    private boolean ended;

    Take(ReplayHeader header, StateProbe probe) {
        this.header = header;
        this.probe = probe;
    }

    // Its first tick is the next one
    void show(IInputManager inputs, boolean focused) {
        InputsAccess.devices().capture(inputs, focused, current);
        start = write(current::writeStart);
        shown = true;
    }

    // Cut before the end of its scene: too long
    boolean isEnded() { return ended; }

    boolean isRunning() { return shown && !ended; }

    void beginTick(IInputManager inputs, boolean focused, long nanos) {
        if (!isRunning())
            return;
        InputsAccess.IDeviceFrame before = current;
        current = previous;
        previous = before;
        InputsAccess.devices().capture(inputs, focused, current);
        tick.nanos = nanos;
        tick.commands = List.of();
        inTick = true;
    }

    void command(ECommandLevel level, String line) {
        if (!inTick)
            return;
        if (tick.commands.isEmpty())
            tick.commands = new ArrayList<>();
        tick.commands.add(new TapeTick.Command(level, line));
    }

    void endTick() {
        if (!inTick)
            return;
        probe.read(tick);
        writeTick();
        writtenNames = tick.names;
        if (tape.size() > MAX_BYTES) {
            end();
            Logger.Warn(Logger.CATEGORY_ENGINE, "Replays: the scene " + header.sceneClass + " lasts too long, its "
                    + "recording stops here (" + header.ticks + " ticks)");
        }
    }

    // A tick cut by an exception: what it read is kept, that the replay fails in the same way
    void fail(Throwable error) {
        if (ended)
            return;
        if (inTick) {
            tick.checked = false;
            writeTick();
        }
        header.failure = error == null ? "the engine failed" : error.toString();
        end();
    }

    private void writeTick() {
        inTick = false;
        try {
            tick.write(out, writtenNames);
            current.write(out, previous);
        } catch (IOException e) {
            throw new IllegalStateException("Not written in memory", e);
        }
        ++header.ticks;
        header.nanos += tick.nanos;
    }

    // The scene is left: the tick in progress is not one of it
    void end() {
        inTick = false;
        ended = true;
    }

    // What is recorded so far
    Replay replay() {
        // A copy of the header, which goes on
        return new Replay(ReplayHeader.FromJson(header.toJson()), start, tape.toByteArray());
    }

    private interface IWriting {
        void write(DataOutputStream out) throws IOException;
    }

    private static byte[] write(IWriting writing) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            writing.write(new DataOutputStream(bytes));
        } catch (IOException e) {
            throw new IllegalStateException("Not written in memory", e);
        }
        return bytes.toByteArray();
    }
}
