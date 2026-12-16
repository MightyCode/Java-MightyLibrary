package io.github.mightycode.mightylib.integrations.discord.internal;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * The frames of the local IPC of Discord, the same both ways: the opcode (int32, little endian), the length of the
 * payload in bytes (int32, little endian), then the payload, JSON in UTF-8.
 */
public final class DiscordFrames {
    public static final int HANDSHAKE = 0;
    public static final int FRAME = 1;
    public static final int CLOSE = 2;
    public static final int PING = 3;
    public static final int PONG = 4;

    // A longer frame is refused: a corrupted length must not allocate gigabytes (READY, the largest, is a few KiB)
    public static final int MAX_PAYLOAD_BYTES = 1 << 20;
    static final int HEADER_BYTES = 2 * Integer.BYTES;

    private DiscordFrames() {}

    /**
     * The bytes of a frame, header included.
     * @throws IllegalArgumentException for an unknown opcode or a payload over {@link #MAX_PAYLOAD_BYTES}
     */
    public static byte[] encode(int opcode, String payload) {
        checkOpcode(opcode);
        byte[] json = payload.getBytes(StandardCharsets.UTF_8);
        if (json.length > MAX_PAYLOAD_BYTES)
            throw new IllegalArgumentException("Frame of " + json.length + " bytes, at most " + MAX_PAYLOAD_BYTES);
        byte[] bytes = new byte[HEADER_BYTES + json.length];
        writeIntLE(bytes, 0, opcode);
        writeIntLE(bytes, Integer.BYTES, json.length);
        System.arraycopy(json, 0, bytes, HEADER_BYTES, json.length);
        return bytes;
    }

    public static String opcodeName(int opcode) {
        switch (opcode) {
            case HANDSHAKE: return "HANDSHAKE";
            case FRAME: return "FRAME";
            case CLOSE: return "CLOSE";
            case PING: return "PING";
            case PONG: return "PONG";
            default: return "UNKNOWN(" + opcode + ")";
        }
    }

    private static void checkOpcode(int opcode) {
        if (opcode < HANDSHAKE || opcode > PONG)
            throw new IllegalArgumentException("Unknown opcode " + opcode);
    }

    private static void writeIntLE(byte[] bytes, int offset, int value) {
        bytes[offset] = (byte) value;
        bytes[offset + 1] = (byte) (value >>> 8);
        bytes[offset + 2] = (byte) (value >>> 16);
        bytes[offset + 3] = (byte) (value >>> 24);
    }

    private static int readIntLE(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFF) | (bytes[offset + 1] & 0xFF) << 8 | (bytes[offset + 2] & 0xFF) << 16
                | (bytes[offset + 3] & 0xFF) << 24;
    }

    /** A whole frame received. */
    public static final class Frame {
        private final int opcode;
        private final String payload;

        public Frame(int opcode, String payload) {
            this.opcode = opcode;
            this.payload = payload;
        }

        public int opcode() { return opcode; }

        public String payload() { return payload; }

        @Override
        public String toString() {
            return opcodeName(opcode) + " " + payload;
        }
    }

    /**
     * Gathers the bytes as they arrive (in any pieces) and gives the whole frames in their order. One per connection,
     * used by one thread.
     */
    public static final class Reader {
        private byte[] buffer = new byte[4096];
        private int size;

        /** Adds bytes received. */
        public void feed(byte[] bytes, int offset, int length) {
            if (size + length > buffer.length)
                buffer = Arrays.copyOf(buffer, Math.max(buffer.length * 2, size + length));
            System.arraycopy(bytes, offset, buffer, size, length);
            size += length;
        }

        /**
         * The next whole frame, null while it has not fully arrived.
         * @throws IOException for an unknown opcode or a length out of bounds: the connection can't be read anymore
         */
        public Frame next() throws IOException {
            if (size < HEADER_BYTES)
                return null;
            int opcode = readIntLE(buffer, 0);
            int length = readIntLE(buffer, Integer.BYTES);
            if (opcode < HANDSHAKE || opcode > PONG)
                throw new IOException("Unknown opcode " + opcode + " received");
            if (length < 0 || length > MAX_PAYLOAD_BYTES)
                throw new IOException("Frame of " + length + " bytes announced, at most " + MAX_PAYLOAD_BYTES);
            int total = HEADER_BYTES + length;
            if (size < total)
                return null;

            String payload = new String(buffer, HEADER_BYTES, length, StandardCharsets.UTF_8);
            System.arraycopy(buffer, total, buffer, 0, size - total);
            size -= total;
            return new Frame(opcode, payload);
        }

        /** The bytes received not yet given as a frame. */
        public int pending() {
            return size;
        }

        /** Forgets the bytes received (new connection). */
        public void clear() {
            size = 0;
        }
    }
}
