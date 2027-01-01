package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.resources.svg.SVGData;
import io.github.mightycode.mightylib.resources.svg.SVGTestAccess;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The logic of the cache of the SVG texture images, without GL: a backend and sources of the test
class SVGTextureCacheTest {
    private static final String BODY = "<rect width='10' height='10' fill='red'/>";

    private final SVGGeometryCache geometries = new SVGGeometryCache(Runnable::run, Runnable::run);
    private final SVGTextureCache cache = new SVGTextureCache(geometries);
    private final Backend backend = new Backend();
    private final SVGData data = SVGTestAccess.data("icon.svg", SVGTestAccess.readBody(BODY));

    SVGTextureCacheTest() {
        cache.setBackend(backend);
        cache.beginFrame();
    }

    private SVGTextureImage.Key key(int width, int height) {
        return new SVGTextureImage.Key().set(data, data.document(), width, height, 0, false, true, false);
    }

    // The rendering of a frame: the next frame begins, the images asked are made
    private void frame() {
        cache.beginFrame();
        cache.rasterize();
    }

    // The values of a handle hidden (id h)
    private static SVGHandleValues hidden(String id) {
        SVGHandleValues values = new SVGHandleValues();
        values.begin();
        values.handle(id);
        values.value(0f);
        values.end();
        return values;
    }

    @Test
    void handlesOfTheSameValuesShareAnImageApartFromTheFile() {
        SVGTextureImage file = cache.shared(key(16, 16));
        SVGTextureImage first = cache.shared(key(16, 16).handles(hidden("h")));
        SVGTextureImage second = cache.shared(key(16, 16).handles(hidden("h")));

        assertSame(first, second);
        assertNotSame(file, first);
        assertNotSame(first, cache.shared(key(16, 16).handles(hidden("g"))));
        assertEquals(2, cache.handlesSharedCount());
        // Empty values: the image of the file
        SVGHandleValues empty = new SVGHandleValues();
        empty.begin();
        empty.end();
        assertSame(file, cache.shared(key(16, 16).handles(empty)));
    }

    @Test
    void theKeyOfASharedImageIsASnapshotOfTheValues() {
        SVGHandleValues values = hidden("h");
        SVGTextureImage image = cache.shared(key(16, 16).handles(values));

        // The renderer writes other values in the same object: the key of the cache keeps the first ones
        values.begin();
        values.handle("h");
        values.value(1f);
        values.end();
        assertNotSame(image, cache.shared(key(16, 16).handles(values)));
        assertSame(image, cache.findShared(key(16, 16).handles(hidden("h"))));
        assertNull(cache.findShared(key(32, 16).handles(hidden("h"))));
    }

    @Test
    void handleValuesAreWrittenInTheOrderOfTheIds() {
        SVGHandleValues values = new SVGHandleValues();
        values.begin();
        values.handle("b");
        assertThrows(IllegalArgumentException.class, () -> values.handle("a"));
        assertThrows(IllegalStateException.class, values::copy);
    }

    @Test
    void oneSharedImagePerKey() {
        SVGTextureImage image = cache.shared(key(32, 32));
        assertSame(image, cache.shared(key(32, 32)));
        assertNotSame(image, cache.shared(key(32, 46)));
        assertNotSame(image, cache.shared(new SVGTextureImage.Key().set(data, data.document(), 32, 32, 0xFF0000FF,
                true, true, false)));
        assertNotSame(image, cache.shared(new SVGTextureImage.Key().set(data, data.document(), 32, 32, 0, false,
                false, false)));
        assertNotSame(image, cache.shared(new SVGTextureImage.Key().set(data, data.document(), 32, 32, 0, false,
                true, true)));
        // The color of currentColor only when set
        assertSame(cache.shared(key(16, 16)), cache.shared(new SVGTextureImage.Key().set(data, data.document(), 16,
                16, 0x12345678, false, true, false)));
        assertFalse(image.isOwn());
        assertFalse(image.isReady());
        assertEquals(6, cache.sharedCount());
    }

    @Test
    void madeAtTheStartOfTheNextRenderingOnceAsked() {
        SVGTextureImage image = cache.shared(key(32, 32));
        Source source = new Source();
        image.aim(3, 0f, 0f, 10f, 10f, 0);
        cache.request(image, source);
        cache.request(image, source);
        assertFalse(image.isReady());
        frame();
        assertTrue(image.isReady());
        assertTrue(image.isMade(0));
        assertFalse(image.isMade(1));
        assertEquals(3, image.madeLevel());
        assertEquals(1, backend.rasterized.size(), "asked twice, made once");
        assertEquals(1L, cache.totalRasterized());
        assertEquals(4L * 34 * 34, cache.bytes());
        assertArrayEquals(new float[]{0f, 0f, 10f, 10f}, image.madeBox());
        // Asked again for a new level: the old image drawn meanwhile
        image.aim(4, 0f, 0f, 10f, 10f, 0);
        cache.request(image, source);
        assertTrue(image.isReady());
        frame();
        assertEquals(4, image.madeLevel());
        assertEquals(1, backend.placed, "the same place for the same size");
    }

    @Test
    void notPreparedKeptWhileDrawnThenForgotten() {
        SVGTextureImage image = cache.shared(key(8, 8));
        Source source = new Source();
        source.ready = false;
        image.aim(0, 0f, 0f, 1f, 1f, 0);
        cache.request(image, source);
        frame();
        assertFalse(image.isReady());
        assertEquals(1, cache.pendingRequests());
        source.ready = true;
        frame();
        assertTrue(image.isReady());

        SVGTextureImage other = cache.shared(key(9, 9));
        Source never = new Source();
        never.ready = false;
        cache.request(other, never);
        for (int i = 0; i <= SVGTextureCache.FORGOTTEN_AFTER_FRAMES + 1; ++i)
            frame();
        assertEquals(0, cache.pendingRequests(), "no longer drawn: forgotten");
    }

    @Test
    void budgetOfPixelsPerFrameAtLeastOneImage() {
        cache.setRasterBudget(100);
        Source source = new Source();
        SVGTextureImage[] images = new SVGTextureImage[3];
        for (int i = 0; i < 3; ++i) {
            images[i] = cache.shared(key(8, 8 + i));
            cache.request(images[i], source);
        }
        frame();
        assertTrue(images[0].isReady());
        assertFalse(images[1].isReady());
        frame();
        assertEquals(64L, cache.lastFramePixels(), "the pixels of the frame before");
        assertTrue(images[1].isReady());
        assertFalse(images[2].isReady(), "in the order asked");
        frame();
        assertTrue(images[2].isReady());

        SVGTextureImage large = cache.shared(key(40, 40));
        cache.request(large, source);
        frame();
        assertTrue(large.isReady(), "one image per frame even beyond the budget");
    }

    @Test
    void budgetDropsTheSharedImagesDrawnTheLongestAgo() {
        Source source = new Source();
        // 34 x 34 texels each
        long imageBytes = 4L * 34 * 34;
        cache.setBudget(3 * imageBytes);
        SVGTextureImage first = cache.shared(key(32, 32));
        cache.request(first, source);
        frame();
        SVGTextureImage own = cache.newOwn(key(32, 32));
        cache.request(own, source);
        frame();
        SVGTextureImage second = cache.shared(key(32, 31));
        cache.request(second, source);
        frame();
        frame();
        // First drawn three frames ago, second two ago: the fourth image drops the first
        SVGTextureImage third = cache.shared(key(31, 31));
        cache.request(third, source);
        frame();
        assertTrue(first.isDropped());
        assertFalse(second.isDropped());
        assertFalse(own.isDropped(), "an image of its own is never dropped by the budget");
        assertTrue(third.isReady());
        assertNotSame(first, cache.shared(key(32, 32)), "looked up again: a new image");
        // The images of this frame and of the last one are kept, beyond the budget
        cache.shared(key(31, 31));
        cache.setBudget(0);
        assertTrue(third.isReady());
        assertTrue(second.isDropped());
        assertEquals(2, backend.releasedCount(), "the first image's place given back, then the second's");
    }

    // A shared image held by renderers is dropped with the last one that lets it go
    @Test
    void sharedImageDroppedWithItsLastRenderer() {
        SVGTextureImage image = cache.shared(key(16, 16));
        cache.retain(image);
        cache.retain(image);
        cache.request(image, new Source());
        frame();
        cache.release(image);
        assertFalse(image.isDropped());
        cache.release(image);
        assertTrue(image.isDropped());
        assertEquals(0, cache.sharedCount());
        assertEquals(0L, cache.bytes());
        assertEquals(1, backend.releasedCount());
        cache.release(image);
        assertEquals(1, backend.releasedCount(), "released once");
    }

    // The budget drops a held image drawn long ago: its renderers' releases then change nothing
    @Test
    void heldImageDroppedByTheBudget() {
        SVGTextureImage image = cache.shared(key(16, 16));
        cache.retain(image);
        cache.request(image, new Source());
        frame();
        frame();
        frame();
        cache.setBudget(0);
        assertTrue(image.isDropped());
        assertEquals(0, cache.sharedCount());
        cache.release(image);
        assertEquals(1, backend.releasedCount(), "its place given back once");
        assertNotSame(image, cache.shared(key(16, 16)), "a new image for its key");
    }

    // No room in the atlas: kept asked, made once there is room
    @Test
    void placeRefusedKeepsTheRequest() {
        backend.full = true;
        Source source = new Source();
        SVGTextureImage image = cache.shared(key(16, 16));
        cache.drawn(image);
        cache.request(image, source);
        frame();
        assertFalse(image.isReady());
        assertEquals(1, source.finished, "what was prepared let go");
        assertEquals(1, cache.pendingRequests());
        backend.full = false;
        cache.drawn(image);
        frame();
        assertTrue(image.isReady());
        assertEquals(4L * 18 * 18, cache.bytes());
    }

    @Test
    void ownImageReleasedAndItsSizeChanges() {
        SVGTextureImage.Key key = key(20, 20);
        SVGTextureImage own = cache.newOwn(key);
        Source source = new Source();
        cache.request(own, source);
        frame();
        assertTrue(own.isReady());
        assertEquals(1, cache.ownCount());
        // A new step: placed again at its new size
        key.set(data, data.document(), 30, 20, 0, false, true, false);
        own.aim(1, 0f, 0f, 1f, 1f, 2);
        cache.request(own, source);
        assertFalse(own.isMade(2), "made at another size");
        frame();
        assertTrue(own.isMade(2));
        assertEquals(2, source.finished, "what was prepared let go after each image");
        assertEquals(2, backend.placed);
        assertEquals(1, backend.releasedCount());
        assertEquals(4L * 32 * 22, cache.bytes());
        cache.releaseOwn(own);
        assertTrue(own.isDropped());
        assertEquals(0, cache.ownCount());
        assertEquals(0L, cache.bytes());
    }

    @Test
    void documentReplacedDropsItsImages() {
        SVGTextureImage image = cache.shared(key(16, 16));
        SVGTextureImage own = cache.newOwn(key(12, 12));
        cache.request(image, new Source());
        cache.request(own, new Source());
        frame();
        assertTrue(image.isReady());
        assertTrue(own.isReady());
        SVGTestAccess.setDocument(data, SVGTestAccess.readBody(BODY));
        frame();
        assertTrue(image.isDropped());
        assertTrue(own.isDropped(), "an image of its own too");
        assertEquals(0, cache.sharedCount());
        assertEquals(0, cache.ownCount());
        assertEquals(0L, cache.bytes());
    }

    // What the test kit waits for before its leak check: the images of a document unloaded given back at the next
    // frame, their places free later
    @Test
    void pendingReleasesUntilThePlacesAreFree() {
        SVGTextureImage image = cache.shared(key(16, 16));
        SVGTextureImage own = cache.newOwn(key(12, 12));
        cache.request(image, new Source());
        cache.request(own, new Source());
        frame();
        assertEquals(0, cache.pendingReleases(), "drawn: nothing to give back");
        SVGTestAccess.setDocument(data, SVGTestAccess.readBody(BODY));
        assertEquals(2, cache.pendingReleases(), "their document replaced, given back at the next frame");
        frame();
        assertTrue(image.isDropped());
        assertEquals(2, cache.pendingReleases(), "given back, not free yet");
        frame();
        assertEquals(0, cache.pendingReleases());

        // A shared image let go by its last renderer: given back at once
        SVGTextureImage held = cache.shared(key(16, 16));
        cache.retain(held);
        cache.request(held, new Source());
        frame();
        cache.release(held);
        assertEquals(1, cache.pendingReleases());
        frame();
        assertEquals(0, cache.pendingReleases());
    }

    @Test
    void sharedImageFromItsFileAsksItsLevel() {
        SVGTextureImage image = cache.shared(key(16, 16));
        image.aim(2, 0f, 0f, 10f, 10f, 0);
        cache.request(image, null);
        frame();
        // Built at once by these executors, but never sent to a GPU: not made
        assertEquals("built", geometries.entry(data).state(2, 1));
        assertFalse(image.isReady());
    }

    // The pixels per virtual pixel are in the key: one image by scale, but for a file without non-scaling stroke
    @Test
    void anImageByScaleOnlyForAFixedStroke() {
        SVGData fixed = SVGTestAccess.data("fixed.svg", SVGTestAccess.readBody("<rect x='2' y='2' width='6' height='6'"
                + " fill='none' stroke='black' vector-effect='non-scaling-stroke'/>"));
        for (SVGData drawn : new SVGData[]{data, fixed}) {
            SVGGeometryCache.Entry entry = geometries.entry(drawn);
            SVGTextureImage one = cache.shared(key(drawn, entry.pixelScale(1)));
            SVGTextureImage three = cache.shared(key(drawn, entry.pixelScale(3)));
            if (drawn == data)
                assertSame(one, three);
            else
                assertNotSame(one, three);
            // The key of the cache is a copy, its scale with it
            assertSame(three, cache.findShared(key(drawn, entry.pixelScale(3))));
            assertEquals(drawn == data ? 1 : 3, three.key().pixelScale());

            // Made from the geometry of its scale
            three.aim(2, 0f, 0f, 10f, 10f, 0);
            cache.request(three, null);
            frame();
            assertEquals("built", entry.state(2, three.key().pixelScale()));
            assertArrayEquals(new int[]{three.key().pixelScale()}, entry.pixelScales());
        }
        // Another file, size or color: the scale of the former one not kept
        assertEquals(1, key(fixed, 3).set(data, data.document(), 16, 16, 0, false, true, false).pixelScale());
    }

    private static SVGTextureImage.Key key(SVGData data, int pixelScale) {
        return new SVGTextureImage.Key().set(data, data.document(), 16, 16, 0, false, true, false)
                .pixelScale(pixelScale);
    }

    // An image of its own whose scale changed is made again
    @Test
    void anOwnImageOfAnotherScaleIsNotMade() {
        SVGTextureImage.Key key = key(data, 1);
        SVGTextureImage own = cache.newOwn(key);
        cache.request(own, new Source());
        frame();
        assertTrue(own.isMade(0));
        key.pixelScale(3);
        assertFalse(own.isMade(0));
    }

    @Test
    void withoutBackendNothingIsMadeAndCloseDropsAll() {
        SVGTextureCache alone = new SVGTextureCache(geometries);
        SVGTextureImage image = alone.shared(key(8, 8));
        alone.request(image, new Source());
        alone.beginFrame();
        alone.rasterize();
        assertFalse(image.isReady());
        assertEquals(0, alone.pendingRequests());

        SVGTextureImage shared = cache.shared(key(8, 8));
        SVGTextureImage own = cache.newOwn(key(8, 8));
        cache.request(shared, new Source());
        cache.request(own, new Source());
        frame();
        cache.close();
        assertTrue(shared.isDropped());
        assertTrue(own.isDropped());
        assertTrue(backend.closed);
        assertEquals(0L, cache.bytes());
        assertThrows(IllegalArgumentException.class, () -> cache.setBudget(-1));
        assertThrows(IllegalArgumentException.class, () -> cache.setRasterBudget(0));
    }

    private static final class Backend implements ISVGTextureBackend {
        final List<SVGTextureImage> rasterized = new ArrayList<>();
        final List<Object> released = new ArrayList<>();
        // The frames of the places given back and not free yet: free at the next frame (the atlas: frames later)
        final List<Long> notFree = new ArrayList<>();
        int placed;
        boolean closed;
        // No room: every place refused
        boolean full;

        @Override
        public boolean place(SVGTextureImage image, long frame) {
            if (full)
                return false;
            ++placed;
            image.place(new Object(), null, 0f, 0f, 1f, 1f);
            return true;
        }

        @Override
        public void release(SVGTextureImage image, long frame) {
            released.add(image.placement());
            notFree.add(frame);
        }

        int releasedCount() {
            return released.size();
        }

        @Override
        public boolean rasterize(SVGTextureImage image, ISVGImageSource source) {
            rasterized.add(image);
            return true;
        }

        @Override
        public void beginFrame(long frame) {
            notFree.removeIf(given -> given < frame);
        }

        @Override
        public long bytes() {
            return 0L;
        }

        @Override
        public int pageCount() {
            return 0;
        }

        @Override
        public int ownTextureCount() {
            return 0;
        }

        @Override
        public int pendingReleases() {
            return notFree.size();
        }

        @Override
        public int maxTextureSize() {
            return 4096;
        }

        @Override
        public void close() {
            closed = true;
        }
    }

    private static final class Source implements ISVGImageSource {
        boolean ready = true;
        // Calls of finished: one after each prepare that returned true
        int finished;

        @Override
        public boolean prepare(SVGTextureImage image) {
            return ready;
        }

        @Override
        public SVGGeometry geometry() {
            return null;
        }

        @Override
        public int[] gradientRows() {
            return null;
        }

        @Override
        public int writeTable(int first, int end) {
            return 0;
        }

        @Override
        public int[] table() {
            return new int[0];
        }

        @Override
        public int extraLayerCount() {
            return 0;
        }

        @Override
        public int extraLayerFirst(int layer) {
            return 0;
        }

        @Override
        public int extraLayerEnd(int layer) {
            return 0;
        }

        @Override
        public float extraLayerOpacity(int layer) {
            return 0f;
        }

        @Override
        public void finished() {
            ++finished;
        }
    }
}
