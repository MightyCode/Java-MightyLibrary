package io.github.mightycode.mightylib.replay;

import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.scenes.Scene;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// A replay played in a scene made again, tick after tick
final class Playback {
    final Replay replay;
    final Scene scene;
    // The last tick to play
    final int until;
    final List<String> warnings = new ArrayList<>();

    private final DataInputStream tape;
    private final TapeTick recorded = new TapeTick();
    private final TapeTick now = new TapeTick();
    // The devices of the tick played, read one over the other
    private final InputsAccess.IDeviceFrame frame = InputsAccess.devices().newFrame();
    private StateProbe probe;

    private int played;
    private int checked;
    private int firstDifference = ReplayReport.NONE;
    private List<String> differences = List.of();

    Playback(Replay replay, Scene scene, int until) {
        this.replay = replay;
        this.scene = scene;
        this.until = Math.min(until, replay.ticks());
        tape = new DataInputStream(new ByteArrayInputStream(replay.tape));
    }

    void setProbe(StateProbe probe) { this.probe = probe; }

    // The devices before the first tick
    InputsAccess.IDeviceFrame readStart() throws IOException {
        frame.readStart(new DataInputStream(new ByteArrayInputStream(replay.start)));
        return frame;
    }

    boolean isOver() { return played >= until; }

    int played() { return played; }

    InputsAccess.IDeviceFrame frame() { return frame; }

    // The next tick
    TapeTick read() throws IOException {
        recorded.read(tape);
        frame.read(tape);
        return recorded;
    }

    // The tick played; true when it is the first one that differs
    boolean check() {
        ++played;
        if (!recorded.checked)
            return false;
        ++checked;
        if (firstDifference != ReplayReport.NONE)
            return false;

        probe.read(now);
        List<String> found = Differences(recorded, now);
        if (found.isEmpty())
            return false;
        firstDifference = played;
        differences = found;
        return true;
    }

    private static List<String> Differences(TapeTick recorded, TapeTick now) {
        // Almost always: nothing to look for
        if (recorded.names.equals(now.names)) {
            boolean same = true;
            for (int i = 0; same && i < now.names.size(); ++i)
                same = recorded.hashes[i] == now.hashes[i];
            if (same)
                return List.of();
        }

        Map<String, Integer> values = new HashMap<>();
        for (int i = 0; i < now.names.size(); ++i)
            values.put(now.names.get(i), now.hashes[i]);
        List<String> found = new ArrayList<>();
        for (int i = 0; i < recorded.names.size(); ++i) {
            String name = recorded.names.get(i);
            Integer value = values.get(name);
            // In one of the two only: a world nobody holds any more is listed until the garbage collector passes
            if (value != null && value != recorded.hashes[i])
                found.add(name);
        }
        return found;
    }

    ReplayReport report() {
        return new ReplayReport(replay, played, checked, firstDifference, differences, warnings);
    }
}
