package io.github.mightycode.mightylib.integrations.discord.internal;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;

/**
 * The named pipes of Windows, opened as a file (Java 11). The bytes arrived are known without blocking:
 * {@link FileInputStream#available()} peeks into the pipe; the stream shares the handle of the file (one connection).
 */
public final class NamedPipeTransport implements IDiscordTransport {
    @Override
    public String name() {
        return "named pipe";
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public IDiscordConnection open(String path) throws IOException {
        RandomAccessFile file = new RandomAccessFile(path, "rw");
        try {
            return new PipeConnection(file);
        } catch (IOException | RuntimeException e) {
            file.close();
            throw e;
        }
    }

    private static final class PipeConnection implements IDiscordConnection {
        private final RandomAccessFile file;
        private final FileInputStream input;

        PipeConnection(RandomAccessFile file) throws IOException {
            this.file = file;
            this.input = new FileInputStream(file.getFD());
        }

        @Override
        public void write(byte[] bytes) throws IOException {
            file.write(bytes);
        }

        @Override
        public int read(byte[] buffer) throws IOException {
            // Throws once Discord closed its end ("The pipe has been ended")
            int available = input.available();
            if (available <= 0)
                return 0;
            return input.read(buffer, 0, Math.min(available, buffer.length));
        }

        @Override
        public void close() {
            try {
                input.close();
            } catch (IOException ignored) {
                // Closed by the file just after
            }
            try {
                file.close();
            } catch (IOException ignored) {
                // Nothing more to release
            }
        }
    }
}
