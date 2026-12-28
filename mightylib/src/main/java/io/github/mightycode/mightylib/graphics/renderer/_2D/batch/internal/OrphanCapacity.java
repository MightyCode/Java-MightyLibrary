package io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal;

/*
 * The size given to a buffer orphaned at each upload (glBufferData without data, then glBufferSubData): the same from
 * one upload to the next, which the drivers reuse best; at least doubled by an upload that does not fit; brought back
 * once WINDOW uploads in a row used less than a quarter of it. An orphaned buffer is allocated again whole at each
 * upload: kept at its largest size, one huge upload would slow down every later one where the memory is the one of the
 * CPU (llvmpipe). Without GL.
 */
final class OrphanCapacity {
    // Uploads looked at before the size is brought back: a large one that comes back within them keeps it
    static final int WINDOW = 128;
    private static final int SHRINK_FACTOR = 4;

    private final long initialBytes;
    private long bytes;
    // The largest upload of the current window, and how many it counts
    private long largest;
    private int uploads;

    OrphanCapacity(long initialBytes) {
        this.initialBytes = initialBytes;
        bytes = initialBytes;
    }

    long bytes() {
        return bytes;
    }

    // The size of the buffer for this upload, at least its bytes
    long next(long uploadBytes) {
        largest = Math.max(largest, uploadBytes);
        ++uploads;
        if (uploadBytes > bytes) {
            bytes = Math.max(uploadBytes, bytes * 2);
            startWindow();
        } else if (uploads == WINDOW) {
            // Twice the largest one: a little more next time does not make it grow again
            if (largest < bytes / SHRINK_FACTOR)
                bytes = Math.max(initialBytes, largest * 2);
            startWindow();
        }
        return bytes;
    }

    private void startWindow() {
        largest = 0;
        uploads = 0;
    }
}
