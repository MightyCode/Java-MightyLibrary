package io.github.mightycode.mightylib.network;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

// The messages on the wire, the same both ways (ServerTcp, ClientTcp): the length in bytes (int, big endian), then
// the text in UTF-8
final class MessageFrames {
    // A longer message is refused: a corrupted length must not allocate gigabytes
    static final int MAX_BYTES = 1 << 20;
    private static final int LENGTH_BYTES = Integer.BYTES;

    private MessageFrames() {}

    static DataInputStream input(Socket socket) throws IOException {
        return new DataInputStream(new BufferedInputStream(socket.getInputStream()));
    }

    static DataOutputStream output(Socket socket) throws IOException {
        return new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
    }

    static void write(DataOutputStream out, String message) throws IOException {
        byte[] bytes = message.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_BYTES)
            throw new IOException("Message of " + bytes.length + " bytes, at most " + MAX_BYTES);
        out.writeInt(bytes.length);
        out.write(bytes);
        out.flush();
    }

    // The next whole message, null while it has not fully arrived: never blocks (the input of input(socket))
    static String readIfComplete(DataInputStream in) throws IOException {
        if (in.available() < LENGTH_BYTES)
            return null;

        // Only the length is read before a reset: a larger limit would let the buffer grow to the whole message
        in.mark(LENGTH_BYTES);
        int length = in.readInt();
        if (length < 0 || length > MAX_BYTES)
            throw new IOException("Message of " + length + " bytes announced, at most " + MAX_BYTES);
        if (in.available() < length) {
            in.reset();
            return null;
        }

        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
