package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.IdentityHashMap;

/*
 * The images of SVG files drawn into textures (SVGRenderer in texture mode), one cache per engine, main thread. A
 * shared image per key (file and document, size, currentColor, anti-aliasing, color space) for the renderers whose
 * handles are all as the file has them; an image of its own for a renderer with a changed handle (made again when its
 * handles change).
 *
 * An image is asked (request) when a draw needs it (new key, step changed, handle changed) and made at the start of the
 * rendering of the next frame (rasterize: never in the middle of the batch, the binding of a framebuffer is a barrier),
 * in the order asked, within a budget of pixels per frame (at least one image per frame): the rest waits for the next
 * frame, the renderers drawing in vector meanwhile. Bounded by a budget in bytes (texels of the images placed, 4 bytes
 * each): beyond it, the shared images drawn the longest ago are dropped (never one drawn during the current or the last
 * frame, never an image of its own). A document replaced (reload) or unloaded drops its images (shared and of their
 * own) at the next frame. A shared image held by renderers (retain) is dropped once the last one lets it go (release:
 * unloaded, another size or state), so that a scene that ends leaves no image behind. Without backend (no OpenGL)
 * nothing is made: the renderers draw in vector.
 */
public final class SVGTextureCache {
    public static final long DEFAULT_BUDGET = 64L << 20;
    public static final long DEFAULT_RASTER_BUDGET = 1L << 20;
    // A request not made for that many frames, its image no longer drawn, is forgotten
    static final int FORGOTTEN_AFTER_FRAMES = 2;

    private final SVGGeometryCache geometries;
    private final SVGImageTable fileTable = new SVGImageTable();
    private final SVGImageAim fileAim = new SVGImageAim();
    private final Map<SVGTextureImage.Key, SVGTextureImage> shared = new HashMap<>();
    private final Set<SVGTextureImage> own = Collections.newSetFromMap(new IdentityHashMap<>());
    private final ArrayDeque<SVGTextureImage> requests = new ArrayDeque<>();
    private ISVGTextureBackend backend;
    private long budget = DEFAULT_BUDGET;
    private long rasterBudget = DEFAULT_RASTER_BUDGET;
    private long bytes;
    private long frame;
    private boolean closed;

    // Counters: of the frame being drawn, of the last complete frame, since the start
    private int rasterizedThisFrame, fallbacksThisFrame;
    private long pixelsThisFrame;
    private int lastFrameRasterized, lastFrameFallbacks;
    private long lastFramePixels;
    private long totalRasterized, totalDropped;

    // geometries: the cache of the geometries of the same engine, where the shared images read their levels
    public SVGTextureCache(SVGGeometryCache geometries) {
        if (geometries == null)
            throw new IllegalArgumentException("The SVG texture cache needs the cache of the geometries");
        this.geometries = geometries;
    }

    // Where the images are placed and made (the engine once it has OpenGL); null: none made
    public void setBackend(ISVGTextureBackend backend) {
        this.backend = backend;
    }

    public boolean hasBackend() {
        return backend != null && !closed;
    }

    // ---- Images ----

    /*
     * The shared image of the key (copied when created), created when missing (not made yet: request it); marked as
     * drawn during this frame
     */
    public SVGTextureImage shared(SVGTextureImage.Key key) {
        SVGTextureImage image = shared.get(key);
        if (image == null) {
            image = new SVGTextureImage(new SVGTextureImage.Key(key), false);
            shared.put(image.key(), image);
        }
        image.drawnAt(frame);
        return image;
    }

    // The shared image of the key if there is one (nothing created, not marked as drawn)
    public SVGTextureImage findShared(SVGTextureImage.Key key) {
        return shared.get(key);
    }

    /*
     * A new image of its own for a renderer (its key, kept by the renderer: set it before each request; its size may
     * change), until releaseOwn
     */
    public SVGTextureImage newOwn(SVGTextureImage.Key key) {
        SVGTextureImage image = new SVGTextureImage(key, true);
        own.add(image);
        return image;
    }

    // A renderer draws the shared image (until release)
    public void retain(SVGTextureImage image) {
        if (!image.isOwn())
            image.addUsers(1);
    }

    // The renderer no longer draws the shared image: dropped with its last renderer
    public void release(SVGTextureImage image) {
        if (image == null || image.isOwn() || image.users() <= 0)
            return;
        image.addUsers(-1);
        if (image.users() == 0 && !image.isDropped() && shared.get(image.key()) == image) {
            shared.remove(image.key());
            drop(image);
        }
    }

    // The image of its own is no longer drawn: its place given back
    public void releaseOwn(SVGTextureImage image) {
        if (image == null || !image.isOwn() || !own.remove(image))
            return;
        free(image);
        image.setDropped();
    }

    // The image is drawn during this frame (an image of its own: shared ones are marked by shared)
    public void drawn(SVGTextureImage image) {
        image.drawnAt(frame);
    }

    /*
     * Asks the image to be made at the start of the rendering of the next frame (at most once until then), from its
     * aim (SVGTextureImage.aim); a shared image from its file when source is null, an image of its own from its source
     */
    public void request(SVGTextureImage image, ISVGImageSource source) {
        if (closed || backend == null || image.isDropped())
            return;
        if (!image.isOwn() && source == null && image.source() == null)
            image.setSource(new FileSource());
        else if (source != null)
            image.setSource(source);
        if (image.isRequested())
            return;
        image.setRequested(true);
        requests.add(image);
    }

    // A renderer in texture mode drew in vector (its image not made yet)
    public void countFallback() {
        ++fallbacksThisFrame;
    }

    // ---- Frames ----

    // A new frame: the images of a replaced document dropped, the free places collected
    public void beginFrame() {
        ++frame;
        lastFrameRasterized = rasterizedThisFrame;
        lastFramePixels = pixelsThisFrame;
        lastFrameFallbacks = fallbacksThisFrame;
        rasterizedThisFrame = fallbacksThisFrame = 0;
        pixelsThisFrame = 0;
        Iterator<SVGTextureImage> iterator = shared.values().iterator();
        while (iterator.hasNext()) {
            SVGTextureImage image = iterator.next();
            if (IsReplaced(image)) {
                iterator.remove();
                drop(image);
            }
        }
        // Those of their own too: their renderer asks a new one (isDropped) at its next draw
        Iterator<SVGTextureImage> owned = own.iterator();
        while (owned.hasNext()) {
            SVGTextureImage image = owned.next();
            if (IsReplaced(image)) {
                owned.remove();
                drop(image);
            }
        }
        if (backend != null && !closed)
            backend.beginFrame(frame);
    }

    /*
     * At the start of the rendering of the frame (main thread, main context, outside of any batch): makes the images
     * asked, in that order, within the budget of pixels of the frame (at least one)
     */
    public void rasterize() {
        if (backend == null || closed)
            return;
        int count = requests.size();
        for (int i = 0; i < count; ++i) {
            SVGTextureImage image = requests.poll();
            if (image == null || image.isDropped() || !image.isRequested())
                continue;
            long pixels = (long) image.width() * image.height();
            if (rasterizedThisFrame > 0 && pixelsThisFrame + pixels > rasterBudget) {
                // Over the budget: this one and the rest wait for the next frame, this one first
                requests.addFirst(image);
                return;
            }
            if (!make(image)) {
                // Kept while it is still drawn; forgotten once no longer drawn
                if (image.lastFrame() + FORGOTTEN_AFTER_FRAMES >= frame)
                    requests.add(image);
                else
                    image.setRequested(false);
            }
        }
    }

    // Places then makes the image; false when it can't at this frame
    private boolean make(SVGTextureImage image) {
        ISVGImageSource source = image.source();
        if (source == null || !source.prepare(image))
            return false;
        boolean made;
        try {
            if (!image.isPlaced()) {
                free(image);
                if (!backend.place(image, frame))
                    return false;
                bytes += 4L * image.texels();
                trim();
            }
            made = backend.rasterize(image, source);
        } finally {
            source.finished();
        }
        if (!made)
            return false;
        image.made();
        image.setRequested(false);
        ++rasterizedThisFrame;
        ++totalRasterized;
        pixelsThisFrame += (long) image.width() * image.height();
        return true;
    }

    // Beyond the budget: the shared images drawn the longest ago dropped, never one of this frame or the last
    private void trim() {
        while (bytes > budget) {
            SVGTextureImage oldest = null;
            for (SVGTextureImage image : shared.values()) {
                if (image.placement() != null && !image.isRequested() && image.lastFrame() + 1 < frame
                        && (oldest == null || image.lastFrame() < oldest.lastFrame()))
                    oldest = image;
            }
            if (oldest == null)
                return;
            shared.remove(oldest.key());
            drop(oldest);
        }
    }

    // Its document replaced (reload) or unloaded: dropped at the next frame
    private static boolean IsReplaced(SVGTextureImage image) {
        SVGTextureImage.Key key = image.key();
        return key.data() != null && key.data().document() != key.document();
    }

    /*
     * The places not free yet: those of the images of a document replaced or unloaded (given back at the next frame),
     * and those given back to the backend (free frames later, the frames the GPU may still draw with them). 0 once a
     * scene that left has nothing of its own left on the GPU.
     */
    public int pendingReleases() {
        if (backend == null || closed)
            return 0;
        int count = backend.pendingReleases();
        for (SVGTextureImage image : shared.values()) {
            if (image.placement() != null && IsReplaced(image))
                ++count;
        }
        for (SVGTextureImage image : own) {
            if (image.placement() != null && IsReplaced(image))
                ++count;
        }
        return count;
    }

    private void drop(SVGTextureImage image) {
        free(image);
        image.setDropped();
        ++totalDropped;
    }

    // Its place given back, its bytes no longer counted
    private void free(SVGTextureImage image) {
        if (image.placement() == null)
            return;
        if (backend != null && !closed)
            backend.release(image, frame);
        bytes -= 4L * image.placedTexels();
        image.unplace();
    }

    // The engine stops: every image dropped, the textures deleted
    public void close() {
        if (closed)
            return;
        for (SVGTextureImage image : new ArrayList<>(shared.values()))
            drop(image);
        shared.clear();
        for (SVGTextureImage image : new ArrayList<>(own))
            releaseOwn(image);
        requests.clear();
        if (backend != null)
            backend.close();
        closed = true;
    }

    public boolean isClosed() {
        return closed;
    }

    // ---- Settings and counters ----

    public long budget() {
        return budget;
    }

    // In bytes (0 or more): the shared images beyond it are dropped, from the one drawn the longest ago
    public void setBudget(long budget) {
        if (budget < 0)
            throw new IllegalArgumentException("The budget of the SVG textures can't be negative: " + budget);
        this.budget = budget;
        trim();
    }

    public long rasterBudget() {
        return rasterBudget;
    }

    // The pixels made per frame (1 or more): at least one image is made per frame, even larger
    public void setRasterBudget(long pixels) {
        if (pixels < 1)
            throw new IllegalArgumentException("The budget of the SVG rasterizations is at least 1 pixel: " + pixels);
        this.rasterBudget = pixels;
    }

    // The bytes of the images placed (4 per texel, margins included)
    public long bytes() {
        return bytes;
    }

    public long gpuBytes() {
        return backend == null || closed ? 0L : backend.bytes();
    }

    public int pageCount() {
        return backend == null || closed ? 0 : backend.pageCount();
    }

    public int ownTextureCount() {
        return backend == null || closed ? 0 : backend.ownTextureCount();
    }

    // The largest size of an image on an axis, 0 without backend
    public int maxTextureSize() {
        return backend == null || closed ? 0 : backend.maxTextureSize();
    }

    // The backend (the atlas with OpenGL), null when none
    public ISVGTextureBackend backend() {
        return closed ? null : backend;
    }

    public int sharedCount() {
        return shared.size();
    }

    // The shared images of handles away from the file (their key holds the values of the handles)
    public int handlesSharedCount() {
        int count = 0;
        for (SVGTextureImage image : shared.values()) {
            if (image.key().handlesValues() != null)
                ++count;
        }
        return count;
    }

    public int ownCount() {
        return own.size();
    }

    public int pendingRequests() {
        return requests.size();
    }

    public long frame() {
        return frame;
    }

    public int lastFrameRasterized() {
        return lastFrameRasterized;
    }

    public long lastFramePixels() {
        return lastFramePixels;
    }

    public int lastFrameFallbacks() {
        return lastFrameFallbacks;
    }

    public long totalRasterized() {
        return totalRasterized;
    }

    public long totalDropped() {
        return totalDropped;
    }

    // The images known, shared then of their own (a copy, for the command svg atlas)
    public List<SVGTextureImage> images() {
        List<SVGTextureImage> images = new ArrayList<>(shared.values());
        images.addAll(own);
        return images;
    }

    /*
     * The source of a shared image: its file at its level, the elements as the file has them. One per shared image;
     * the table of the cache, made one image at a time.
     */
    private final class FileSource implements ISVGImageSource, SVGImageAim.ILevels {
        private SVGGeometryCache.Entry entry;
        private SVGGeometry geometry;
        private int[] gradientRows;
        private SVGTextureImage image;

        @Override
        public boolean prepare(SVGTextureImage image) {
            this.image = image;
            SVGTextureImage.Key key = image.key();
            SVGDocument document = key.data().document();
            if (document == null || document != key.document())
                return false;
            entry = geometries.entry(key.data());
            // The level of the image: a first guess from the geometry drawn by the renderer that asked it
            if (entry == null || !fileAim.settle(image.level(), this)) {
                finished();
                return false;
            }
            fileAim.to(image, 0);
            // Marked as drawn: kept by the budget of the geometries during this frame
            entry.draw(image.level(), PathDetail.MAX_LEVEL, key.pixelScale());
            gradientRows = entry.gradientRows(geometry);
            return true;
        }

        @Override
        public boolean aim(int level, SVGImageAim aim) {
            int pixelScale = image.key().pixelScale();
            geometry = entry.built(level, pixelScale);
            if (geometry == null || geometry.range() == null) {
                entry.prepare(level, pixelScale);
                return false;
            }
            if (!geometry.hasBox())
                return false;
            aim.set(image.width(), image.height(), geometry.minX(), geometry.minY(), geometry.maxX(), geometry.maxY(),
                    geometry.pixelMargin(), 1f);
            return true;
        }

        @Override
        public SVGGeometry geometry() {
            return geometry;
        }

        @Override
        public int[] gradientRows() {
            return gradientRows;
        }

        @Override
        public int writeTable(int first, int end) {
            SVGTextureImage.Key key = image.key();
            return fileTable.write(geometry, gradientRows, null, key.currentColor(), key.currentColorSet(), first,
                    end);
        }

        @Override
        public int[] table() {
            return fileTable.table();
        }

        @Override
        public int extraLayerCount() {
            return 0;
        }

        @Override
        public int extraLayerFirst(int layer) {
            throw new IndexOutOfBoundsException("No extra layer in a file: " + layer);
        }

        @Override
        public int extraLayerEnd(int layer) {
            throw new IndexOutOfBoundsException("No extra layer in a file: " + layer);
        }

        @Override
        public float extraLayerOpacity(int layer) {
            throw new IndexOutOfBoundsException("No extra layer in a file: " + layer);
        }

        @Override
        public void finished() {
            entry = null;
            geometry = null;
            gradientRows = null;
            image = null;
        }
    }
}
