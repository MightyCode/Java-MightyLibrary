package io.github.mightycode.mightylib.integrations.discord.internal;

/** The transport of this system: named pipes on Windows, Unix sockets elsewhere (Java 16 and later). */
public final class DiscordTransports {
    private DiscordTransports() {}

    public static IDiscordTransport current() {
        return DiscordPaths.isWindows(System.getProperty("os.name", "")) ? new NamedPipeTransport()
                : new UnixSocketTransport();
    }

    /** Whether Unix sockets can be used by this JVM (the version of UnixSocketTransport the JVM chose). */
    public static boolean isUnixSocketAvailable() {
        return new UnixSocketTransport().isAvailable();
    }
}
