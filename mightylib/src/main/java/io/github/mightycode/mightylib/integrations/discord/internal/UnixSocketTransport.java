package io.github.mightycode.mightylib.integrations.discord.internal;

import java.io.IOException;

/**
 * The Unix sockets of Linux and macOS. This version, for Java 11 to 15, has none (no Unix socket in Java before 16):
 * the jar holds another one for Java 16 and later (META-INF/versions/16), chosen by the JVM. Both have the same public
 * members.
 */
public final class UnixSocketTransport implements IDiscordTransport {
    @Override
    public String name() {
        return "unix socket";
    }

    @Override
    public boolean isAvailable() {
        return false;
    }

    @Override
    public IDiscordConnection open(String path) throws IOException {
        throw new IOException("Unix sockets need Java 16 or later");
    }
}
