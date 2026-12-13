package io.github.mightycode.mightylib.integrations.discord.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

// The Java 16 version of the Unix socket transport, as a JVM 16 or later takes it from the multi-release jar: loaded
// from target/classes/META-INF/versions/16 by its own class loader (a multi-release folder is only read in a jar),
// against a fake Discord on a real Unix socket (Windows 10 and later have them too). Compiled in Java 16.
class UnixSocketTransportTest {
    private static final String NAME = "io.github.mightycode.mightylib.integrations.discord.internal.UnixSocketTransport";
    private static final Path VERSIONED = Paths.get("target", "classes", "META-INF", "versions", "16");

    // Defines the classes of the Java 16 version, the rest from the classpath
    private static final class Java16Loader extends ClassLoader {
        Java16Loader() {
            super(UnixSocketTransportTest.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.equals(NAME) && !name.startsWith(NAME + "$"))
                return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded != null)
                    return loaded;
                try {
                    byte[] bytes = Files.readAllBytes(VERSIONED.resolve(name.replace('.', '/') + ".class"));
                    return defineClass(name, bytes, 0, bytes.length);
                } catch (IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
            }
        }
    }

    private static IDiscordTransport java16Transport() {
        try {
            return (IDiscordTransport) Class.forName(NAME, true, new Java16Loader()).getConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void java11VersionHasNoUnixSocket() {
        assertFalse(new UnixSocketTransport().isAvailable());
        assertThrows(IOException.class, () -> new UnixSocketTransport().open("/tmp/discord-ipc-0"));
    }

    @Test
    void framesGoBothWaysThenDiscordCloses(@TempDir Path folder) throws IOException {
        IDiscordTransport transport = java16Transport();
        assertTrue(transport.isAvailable());
        assertEquals("unix socket", transport.name());

        Path socket = folder.resolve("discord-ipc-0");
        try (ServerSocketChannel server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)) {
            server.bind(UnixDomainSocketAddress.of(socket));
            IDiscordConnection connection = transport.open(socket.toString());
            try (SocketChannel discord = server.accept()) {
                byte[] buffer = new byte[256];
                assertEquals(0, connection.read(buffer), "nothing arrived: no wait");

                byte[] handshake = DiscordFrames.encode(DiscordFrames.HANDSHAKE, "{\"v\":1}");
                connection.write(handshake);
                ByteBuffer received = ByteBuffer.allocate(handshake.length);
                while (received.hasRemaining())
                    discord.read(received);
                assertArrayEquals(handshake, received.array());

                byte[] ready = DiscordFrames.encode(DiscordFrames.FRAME, "{\"evt\":\"READY\"}");
                discord.write(ByteBuffer.wrap(ready));
                DiscordFrames.Reader reader = new DiscordFrames.Reader();
                DiscordFrames.Frame frame = null;
                long until = System.nanoTime() + 5_000_000_000L;
                while (frame == null && System.nanoTime() < until) {
                    int count = connection.read(buffer);
                    if (count > 0)
                        reader.feed(buffer, 0, count);
                    frame = reader.next();
                }
                assertNotNull(frame);
                assertEquals("{\"evt\":\"READY\"}", frame.payload());
            }

            // Discord closed its end
            byte[] buffer = new byte[16];
            int count = 0;
            long until = System.nanoTime() + 5_000_000_000L;
            while (count == 0 && System.nanoTime() < until)
                count = connection.read(buffer);
            assertEquals(-1, count);
            connection.close();
        }
    }

    @Test
    void nothingListeningIsAnIOException(@TempDir Path folder) {
        IDiscordTransport transport = java16Transport();
        assertThrows(IOException.class, () -> transport.open(folder.resolve("discord-ipc-3").toString()));
    }

    @Test
    void versionedClassIsInTheMultiReleaseFolder() {
        assertTrue(Files.isRegularFile(VERSIONED.resolve(NAME.replace('.', '/') + ".class")));
    }
}
