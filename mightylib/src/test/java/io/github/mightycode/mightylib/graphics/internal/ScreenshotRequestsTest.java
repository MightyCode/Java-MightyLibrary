package io.github.mightycode.mightylib.graphics.internal;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;

// The captures asked for a window, without GL: one queue per window, cancelled for that window only
class ScreenshotRequestsTest {
    // Id of a window that no GLFW window has in a test: never read, nothing waits for it
    private static final long NO_WINDOW = 0x7E57_0001L;

    @Test
    void aCancelledRequestOfPixelsFailsAndIsForgotten() {
        ScreenshotRequests window = new ScreenshotRequests();
        ScreenshotRequests other = new ScreenshotRequests();
        CompletableFuture<ScreenshotRequests.Pixels> cancelled = window.requestPixels();
        CompletableFuture<ScreenshotRequests.Pixels> kept = other.requestPixels();
        try {
            window.cancelPixels();
            CompletionException e = assertThrows(CompletionException.class, cancelled::join);
            assertInstanceOf(IOException.class, e.getCause());
            assertFalse(kept.isDone(), "the request of another window is kept");
            assertFalse(window.isRequested());

            // Nothing waits for this window any more: its display reads nothing (no GL call here)
            window.captureIfRequested(NO_WINDOW);
        } finally {
            other.cancelAll();
        }
        assertTrue(kept.isCompletedExceptionally());
    }

    // Closing a window fails what waited for it, files and pixels; the other window keeps its requests
    @Test
    void aDestroyedWindowFailsItsRequestsOnly() {
        ScreenshotRequests closed = new ScreenshotRequests();
        ScreenshotRequests open = new ScreenshotRequests();
        CompletableFuture<File> file = closed.requestFile(new File("never.png"), null, 1f);
        CompletableFuture<ScreenshotRequests.Pixels> pixels = closed.requestPixels();
        CompletableFuture<File> otherFile = open.requestFile(new File("other.png"), new int[]{0, 0, 4, 4}, 0.5f);

        closed.cancelAll();

        CompletionException e = assertThrows(CompletionException.class, file::join);
        assertInstanceOf(IOException.class, e.getCause());
        assertTrue(e.getCause().getMessage().contains("closed"), e.getCause().getMessage());
        assertTrue(pixels.isCompletedExceptionally());
        assertFalse(otherFile.isDone());
        assertTrue(open.isRequested());

        // The pixels of the open window only: its file is kept
        open.cancelPixels();
        assertFalse(otherFile.isDone());
        open.cancelAll();
        assertTrue(otherFile.isCompletedExceptionally());
    }

    @Test
    void theScaleMustBeInZeroOne() {
        ScreenshotRequests window = new ScreenshotRequests();
        assertThrows(IllegalArgumentException.class, () -> window.requestFile(new File("a.png"), null, 0f));
        assertThrows(IllegalArgumentException.class, () -> window.requestFile(new File("a.png"), null, 1.5f));
        assertFalse(window.isRequested());
    }
}
