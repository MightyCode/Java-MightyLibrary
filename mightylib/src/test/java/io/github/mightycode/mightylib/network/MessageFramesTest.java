package io.github.mightycode.mightylib.network;

import org.junit.jupiter.api.Test;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

// A message read only once whole: its length then its text arriving apart, the length read again after a reset,
// a message longer than the buffer of the stream (which does not grow), a length out of bounds refused
class MessageFramesTest {
    private final PipedOutputStream wire = new PipedOutputStream();
    private final DataOutputStream out = new DataOutputStream(wire);
    private final Buffered buffered;
    private final DataInputStream in;

    // The buffer of the stream, to see whether it grew
    private static final class Buffered extends BufferedInputStream {
        Buffered(InputStream in) {
            super(in);
        }

        int capacity() {
            return buf.length;
        }
    }

    MessageFramesTest() throws IOException {
        // As MessageFrames.input: buffered (8 KB), the pipe large enough for a writer on the same thread
        buffered = new Buffered(new PipedInputStream(wire, 1 << 16));
        in = new DataInputStream(buffered);
    }

    @Test
    void aMessageIsReadOnceWhole() throws IOException {
        byte[] text = "Bonjour".getBytes(StandardCharsets.UTF_8);
        assertNull(MessageFrames.readIfComplete(in), "nothing sent");

        out.writeShort(0);
        out.flush();
        assertNull(MessageFrames.readIfComplete(in), "half of the length");

        out.writeShort(text.length);
        out.write(text, 0, 3);
        out.flush();
        assertNull(MessageFrames.readIfComplete(in), "the length and a part of the text");

        out.write(text, 3, text.length - 3);
        out.flush();
        assertEquals("Bonjour", MessageFrames.readIfComplete(in));
        assertNull(MessageFrames.readIfComplete(in), "nothing more");
    }

    // Longer than the buffer of the stream: read once the whole text arrived, the length read again each time
    @Test
    void aMessageLongerThanTheBufferArrivesInParts() throws IOException {
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 40_000; ++i)
            longText.append((char) ('a' + i % 26));
        byte[] text = longText.toString().getBytes(StandardCharsets.UTF_8);

        out.writeInt(text.length);
        for (int from = 0; from < text.length; from += 10_000) {
            assertNull(MessageFrames.readIfComplete(in), "before " + from + " bytes");
            out.write(text, from, Math.min(10_000, text.length - from));
            out.flush();
        }
        MessageFrames.write(out, "next");

        assertEquals(longText.toString(), MessageFrames.readIfComplete(in));
        assertEquals("next", MessageFrames.readIfComplete(in));
        // The mark covers the length only: the buffer never grows to hold a whole message
        assertTrue(buffered.capacity() <= 8192, "buffer of " + buffered.capacity() + " bytes");
    }

    @Test
    void aLengthOutOfBoundsIsRefused() throws IOException {
        out.writeInt(MessageFrames.MAX_BYTES + 1);
        out.flush();
        assertThrows(IOException.class, () -> MessageFrames.readIfComplete(in));
    }
}
