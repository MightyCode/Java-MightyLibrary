package io.github.mightycode.mightylib.integrations.discord.internal;

import java.io.Closeable;
import java.io.IOException;

/** One connection to the Discord client, used by the thread of the client only. */
public interface IDiscordConnection extends Closeable {
    /** Writes the bytes of a whole frame. */
    void write(byte[] bytes) throws IOException;

    /**
     * Reads the bytes already arrived into the buffer, without waiting: their count, 0 when none, -1 when Discord
     * closed the connection.
     */
    int read(byte[] buffer) throws IOException;

    /** Closes the connection; never fails. */
    @Override
    void close();
}
