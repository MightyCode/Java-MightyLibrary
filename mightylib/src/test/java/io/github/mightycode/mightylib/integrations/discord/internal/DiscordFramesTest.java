package io.github.mightycode.mightylib.integrations.discord.internal;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

// The frames of the IPC: header little endian, whole frames read from bytes arriving in any pieces, a length out of
// bounds or an unknown opcode refused
class DiscordFramesTest {
    @Test
    void headerIsLittleEndian() {
        byte[] bytes = DiscordFrames.encode(DiscordFrames.HANDSHAKE, "{\"v\":1,\"client_id\":\"123456789012345678\"}");
        // Opcode 0, then the length 40 = 0x28
        assertArrayEquals(new byte[]{0, 0, 0, 0, 0x28, 0, 0, 0}, java.util.Arrays.copyOf(bytes, 8));
        assertEquals(8 + 40, bytes.length);

        byte[] big = DiscordFrames.encode(DiscordFrames.PONG, repeat(0x1234));
        assertEquals(4, big[0]);
        assertEquals(0x34, big[4]);
        assertEquals(0x12, big[5]);
    }

    @Test
    void frameIsGivenOnlyOnceWhole() throws IOException {
        byte[] bytes = DiscordFrames.encode(DiscordFrames.FRAME, "{\"evt\":\"READY\",\"text\":\"été\"}");
        DiscordFrames.Reader reader = new DiscordFrames.Reader();

        // Byte by byte: nothing until the last
        for (int i = 0; i < bytes.length - 1; ++i) {
            reader.feed(bytes, i, 1);
            assertNull(reader.next(), "at byte " + i);
        }
        reader.feed(bytes, bytes.length - 1, 1);
        DiscordFrames.Frame frame = reader.next();
        assertNotNull(frame);
        assertEquals(DiscordFrames.FRAME, frame.opcode());
        assertEquals("{\"evt\":\"READY\",\"text\":\"été\"}", frame.payload());
        assertNull(reader.next());
        assertEquals(0, reader.pending());
    }

    @Test
    void severalFramesInOnePieceAreGivenInTheirOrder() throws IOException {
        byte[] ping = DiscordFrames.encode(DiscordFrames.PING, "{\"a\":1}");
        byte[] close = DiscordFrames.encode(DiscordFrames.CLOSE, "{}");
        byte[] both = new byte[ping.length + close.length + 3];
        System.arraycopy(ping, 0, both, 0, ping.length);
        System.arraycopy(close, 0, both, ping.length, close.length);
        // The start of a third frame
        byte[] third = DiscordFrames.encode(DiscordFrames.FRAME, "{\"b\":2}");
        System.arraycopy(third, 0, both, ping.length + close.length, 3);

        DiscordFrames.Reader reader = new DiscordFrames.Reader();
        reader.feed(both, 0, both.length);
        assertEquals(DiscordFrames.PING, reader.next().opcode());
        assertEquals(DiscordFrames.CLOSE, reader.next().opcode());
        assertNull(reader.next());
        assertEquals(3, reader.pending());

        reader.feed(third, 3, third.length - 3);
        assertEquals("{\"b\":2}", reader.next().payload());
    }

    @Test
    void largeFrameGrowsTheBuffer() throws IOException {
        String payload = repeat(100_000);
        byte[] bytes = DiscordFrames.encode(DiscordFrames.FRAME, payload);
        DiscordFrames.Reader reader = new DiscordFrames.Reader();
        reader.feed(bytes, 0, 10_000);
        assertNull(reader.next());
        reader.feed(bytes, 10_000, bytes.length - 10_000);
        assertEquals(payload, reader.next().payload());
    }

    @Test
    void lengthOutOfBoundsIsRefused() {
        DiscordFrames.Reader tooLong = new DiscordFrames.Reader();
        tooLong.feed(new byte[]{1, 0, 0, 0, 0, 0, 0x20, 0}, 0, 8);
        IOException error = assertThrows(IOException.class, tooLong::next);
        assertTrue(error.getMessage().contains("at most"), error.getMessage());

        DiscordFrames.Reader negative = new DiscordFrames.Reader();
        negative.feed(new byte[]{1, 0, 0, 0, -1, -1, -1, -1}, 0, 8);
        assertThrows(IOException.class, negative::next);

        assertThrows(IllegalArgumentException.class,
                () -> DiscordFrames.encode(DiscordFrames.FRAME, repeat(DiscordFrames.MAX_PAYLOAD_BYTES + 1)));
    }

    @Test
    void unknownOpcodeIsRefused() {
        DiscordFrames.Reader reader = new DiscordFrames.Reader();
        reader.feed(new byte[]{9, 0, 0, 0, 2, 0, 0, 0, '{', '}'}, 0, 10);
        IOException error = assertThrows(IOException.class, reader::next);
        assertTrue(error.getMessage().contains("opcode 9"), error.getMessage());

        assertThrows(IllegalArgumentException.class, () -> DiscordFrames.encode(5, "{}"));
        assertThrows(IllegalArgumentException.class, () -> DiscordFrames.encode(-1, "{}"));
    }

    @Test
    void payloadIsUtf8() {
        byte[] bytes = DiscordFrames.encode(DiscordFrames.FRAME, "é");
        assertEquals(2, bytes[4]);
        assertEquals("é", new String(bytes, 8, 2, StandardCharsets.UTF_8));
    }

    private static String repeat(int count) {
        StringBuilder text = new StringBuilder(count);
        for (int i = 0; i < count; ++i)
            text.append('x');
        return text.toString();
    }
}
