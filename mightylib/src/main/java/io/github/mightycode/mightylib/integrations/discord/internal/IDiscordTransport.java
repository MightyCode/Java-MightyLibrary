package io.github.mightycode.mightylib.integrations.discord.internal;

import java.io.IOException;

/**
 * Opens the local connection to the Discord client: a named pipe on Windows, a Unix socket elsewhere. Replaced by a
 * fake Discord in the tests.
 */
public interface IDiscordTransport {
    /** The name shown by the command discord (named pipe, unix socket...). */
    String name();

    /** False when this transport can't work here (Unix socket on Java 11): the client does not try again. */
    boolean isAvailable();

    /**
     * Connects to the path.
     * @throws IOException when nothing listens there
     */
    IDiscordConnection open(String path) throws IOException;
}
