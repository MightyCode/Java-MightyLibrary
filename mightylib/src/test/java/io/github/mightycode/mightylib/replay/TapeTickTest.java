package io.github.mightycode.mightylib.replay;

import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// A tick of a replay file: its duration, the commands from outside and the state at its end
class TapeTickTest {
    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    private List<String> previous = List.of();

    private static TapeTick tick(long nanos, List<String> names, int... hashes) {
        TapeTick tick = new TapeTick();
        tick.nanos = nanos;
        tick.names = names;
        tick.hashes = hashes;
        tick.checked = true;
        return tick;
    }

    private int write(TapeTick tick) throws IOException {
        int before = bytes.size();
        tick.write(new DataOutputStream(bytes), previous);
        previous = tick.names;
        return bytes.size() - before;
    }

    @Test
    void theTicksComeBackInOrder() throws IOException {
        TapeTick first = tick(16_666_667, List.of("clock", "random"), 1, -2);
        // Longer than what writeUTF takes
        String script = "lua " + "é".repeat(70_000);
        first.commands = List.of(new TapeTick.Command(ECommandLevel.DEV, script));
        write(first);
        int small = write(tick(0, List.of("clock", "random"), 3, 4));
        assertTrue(small <= 10, "bytes: " + small);
        write(tick(Long.MAX_VALUE, List.of("clock"), 5));
        TapeTick cut = new TapeTick();
        cut.nanos = 7;
        write(cut);

        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        TapeTick read = new TapeTick();
        read.read(in);
        assertEquals(16_666_667, read.nanos);
        assertEquals(List.of("clock", "random"), read.names);
        assertArrayEquals(new int[]{ 1, -2 }, read.hashes);
        assertEquals(1, read.commands.size());
        assertEquals(ECommandLevel.DEV, read.commands.get(0).level);
        assertEquals(script, read.commands.get(0).line);

        read.read(in);
        assertEquals(0, read.nanos);
        assertEquals(List.of(), read.commands);
        assertEquals(List.of("clock", "random"), read.names);
        assertArrayEquals(new int[]{ 3, 4 }, read.hashes);

        read.read(in);
        assertEquals(Long.MAX_VALUE, read.nanos);
        assertEquals(List.of("clock"), read.names);
        assertArrayEquals(new int[]{ 5 }, read.hashes);

        read.read(in);
        assertFalse(read.checked);
        assertEquals(0, in.available());
    }

    @Test
    void somethingElseIsRefused() {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(new byte[]{ 64, 0, 0 }));
        assertThrows(IOException.class, () -> new TapeTick().read(in));
    }
}
