package io.github.mightycode.mightylib.integrations.discord.internal;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;

/**
 * The Unix sockets of Linux and macOS, Java 16 and later (META-INF/versions/16 of the jar). The channel does not block:
 * a read gives the bytes arrived or none. Uses only public members of the other classes: the tests load it by its own
 * class loader. Same public members as the version for Java 11.
 */
public final class UnixSocketTransport implements IDiscordTransport {
    // A frame not written by then: Discord does not read anymore
    private static final long WRITE_TIMEOUT_NANOS = 1_000_000_000L;

    @Override
    public String name() {
        return "unix socket";
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public IDiscordConnection open(String path) throws IOException {
        SocketChannel channel = SocketChannel.open(StandardProtocolFamily.UNIX);
        try {
            channel.connect(UnixDomainSocketAddress.of(path));
            channel.configureBlocking(false);
            return new SocketConnection(channel);
        } catch (IOException | RuntimeException e) {
            channel.close();
            throw e;
        }
    }

    private static final class SocketConnection implements IDiscordConnection {
        private final SocketChannel channel;

        SocketConnection(SocketChannel channel) {
            this.channel = channel;
        }

        @Override
        public void write(byte[] bytes) throws IOException {
            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            long deadline = System.nanoTime() + WRITE_TIMEOUT_NANOS;
            while (buffer.hasRemaining()) {
                if (channel.write(buffer) > 0)
                    continue;
                if (System.nanoTime() > deadline)
                    throw new IOException("Discord does not read the frames");
                try {
                    Thread.sleep(1);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException("Interrupted while writing to Discord");
                }
            }
        }

        @Override
        public int read(byte[] buffer) throws IOException {
            return channel.read(ByteBuffer.wrap(buffer));
        }

        @Override
        public void close() {
            try {
                channel.close();
            } catch (IOException ignored) {
                // Nothing more to release
            }
        }
    }
}
