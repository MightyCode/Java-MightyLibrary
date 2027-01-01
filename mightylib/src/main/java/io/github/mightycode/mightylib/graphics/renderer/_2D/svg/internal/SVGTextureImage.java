package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.resources.svg.SVGData;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;

import java.util.Objects;

/*
 * An image of an SVG file drawn into a texture (SVGTextureCache): its key (file and document, size in pixels, pixels
 * per virtual pixel, currentColor, anti-aliasing, color space of its draws), what it was made of (level of the geometry, box in the user
 * units of the root with its margins, version of the handles for an image of its own) and its place (a region of a page
 * of the atlas, or a texture of its own for a large image: given by the backend). Shared by the renderers of its key
 * while none of their handles is changed; else of its own renderer. Main thread.
 */
public final class SVGTextureImage {
    private final Key key;
    private final boolean own;

    // What the next rasterization makes, then what the image holds once ready
    private int level;
    private final float[] box = new float[4];
    private int version;
    private int madeLevel = Integer.MIN_VALUE;
    private int madeVersion;
    private final float[] madeBox = new float[4];
    private final Key madeKey = new Key();
    private boolean ready;

    // The place given by the backend: its texture coordinates (u0, v0 at the root's minimum corner), its material
    private Object placement;
    private Material material;
    private float u0, v0, u1, v1;
    private int placedWidth, placedHeight;

    // Cache state
    private ISVGImageSource source;
    private boolean requested;
    private boolean dropped;
    private long lastFrame;
    // The renderers that draw a shared image (SVGTextureCache.retain)
    private int users;

    SVGTextureImage(Key key, boolean own) {
        this.key = key;
        this.own = own;
    }

    public Key key() {
        return key;
    }

    // An image of its own renderer (its handles are changed), never shared
    public boolean isOwn() {
        return own;
    }

    public int width() {
        return key.width;
    }

    public int height() {
        return key.height;
    }

    // Dropped by the cache (budget, document replaced, closed): look up again
    public boolean isDropped() {
        return dropped;
    }

    // Made once at least: something can be drawn (maybe of an older level, version or box: isMade)
    public boolean isReady() {
        return ready && !dropped;
    }

    /*
     * Ready and made for its key as it is now (an image of its own: its renderer changes its key) and this version of
     * the handles (0 for a shared image), whatever its level
     */
    public boolean isMade(int version) {
        return isReady() && madeVersion == version && madeKey.equals(key);
    }

    // ---- What the next rasterization makes (set by the renderer when it asks the image) ----

    /*
     * The level of the geometry and the box (user units of the root, margins included: minimum x, y, maximum x, y)
     * the next rasterization makes, and the version of the handles (0 for a shared image)
     */
    public void aim(int level, float minX, float minY, float maxX, float maxY, int version) {
        this.level = level;
        box[0] = minX;
        box[1] = minY;
        box[2] = maxX;
        box[3] = maxY;
        this.version = version;
    }

    public int level() {
        return level;
    }

    // The box the next rasterization makes (read only)
    public float[] box() {
        return box;
    }

    // The box the image holds once ready (read only): where its quad goes
    public float[] madeBox() {
        return madeBox;
    }

    public int madeLevel() {
        return madeLevel;
    }

    // ---- Set by the cache and the backend ----

    void made() {
        madeKey.set(key.data, key.document, key.width, key.height, key.currentColor, key.currentColorSet,
                key.antialiasing, key.linear).pixelScale(key.pixelScale).handles(key.handles);
        madeLevel = level;
        madeVersion = version;
        System.arraycopy(box, 0, madeBox, 0, 4);
        ready = true;
    }

    // The place given by the backend: its object, the material its quads are drawn with, its texture coordinates
    public void place(Object placement, Material material, float u0, float v0, float u1, float v1) {
        this.placement = placement;
        this.material = material;
        this.u0 = u0;
        this.v0 = v0;
        this.u1 = u1;
        this.v1 = v1;
        placedWidth = key.width;
        placedHeight = key.height;
    }

    void unplace() {
        placement = null;
        material = null;
        ready = false;
        madeLevel = Integer.MIN_VALUE;
    }

    public Object placement() {
        return placement;
    }

    boolean isPlaced() {
        return placement != null && placedWidth == key.width && placedHeight == key.height;
    }

    // The material of the page (texture2D, premultiplied blending): what its quads are drawn with; null until placed
    public Material material() {
        return material;
    }

    public float u0() {
        return u0;
    }

    public float v0() {
        return v0;
    }

    public float u1() {
        return u1;
    }

    public float v1() {
        return v1;
    }

    ISVGImageSource source() {
        return source;
    }

    void setSource(ISVGImageSource source) {
        this.source = source;
    }

    boolean isRequested() {
        return requested;
    }

    void setRequested(boolean requested) {
        this.requested = requested;
    }

    void setDropped() {
        dropped = true;
        requested = false;
    }

    int users() {
        return users;
    }

    void addUsers(int count) {
        users += count;
    }

    long lastFrame() {
        return lastFrame;
    }

    void drawnAt(long frame) {
        lastFrame = frame;
    }

    // The texels it takes: its pixels with a margin of a texel around
    public long texels() {
        return (long) (key.width + 2) * (key.height + 2);
    }

    // The texels of its place, at the size it was placed (its key may have changed since)
    long placedTexels() {
        return (long) (placedWidth + 2) * (placedHeight + 2);
    }

    @Override
    public String toString() {
        return "SVGTextureImage(" + key + (own ? ", own" : "") + (ready ? ", level " + madeLevel : ", not made") + ")";
    }

    /*
     * The key of an image: the data and its document (by identity), the size in pixels, the pixels per virtual pixel of
     * its non-scaling strokes (1 for a file without any: SVGGeometryCache.Entry.pixelScale), currentColor (0 and unset:
     * the color property of the file), the anti-aliasing and the color space of its draws (linear: blended in linear
     * and stored encoded, as the vector draw), and for a shared image the values of the handles away from the file
     * (by value; null: the file as it is)
     */
    public static final class Key {
        private SVGData data;
        private SVGDocument document;
        private int width, height;
        private int pixelScale = 1;
        private int currentColor;
        private boolean currentColorSet;
        private boolean antialiasing;
        private boolean linear;
        private SVGHandleValues handles;

        public Key() {
        }

        Key(Key from) {
            set(from.data, from.document, from.width, from.height, from.currentColor, from.currentColorSet,
                    from.antialiasing, from.linear).pixelScale(from.pixelScale);
            // A snapshot: the values of the renderer change after
            handles = from.handles == null ? null : from.handles.copy();
        }

        public Key set(SVGData data, SVGDocument document, int width, int height, int currentColor,
                       boolean currentColorSet, boolean antialiasing, boolean linear) {
            if (width < 1 || height < 1)
                throw new IllegalArgumentException("An SVG texture of " + width + " x " + height + " pixels");
            this.data = data;
            this.document = document;
            this.width = width;
            this.height = height;
            this.currentColor = currentColorSet ? currentColor : 0;
            this.currentColorSet = currentColorSet;
            this.antialiasing = antialiasing;
            this.linear = linear;
            this.pixelScale = 1;
            this.handles = null;
            return this;
        }

        // The pixels per virtual pixel, 1 or more (after set, which puts 1 back)
        public Key pixelScale(int pixelScale) {
            this.pixelScale = pixelScale;
            return this;
        }

        /*
         * The values of the handles away from the file (after set, which removes them): null or empty for the file
         * as it is; kept by reference (the key of a lookup), copied by the key of a new shared image
         */
        public Key handles(SVGHandleValues handles) {
            this.handles = handles == null || handles.isEmpty() ? null : handles;
            return this;
        }

        // No file: the key of no image (nothing of a file kept)
        public Key clear() {
            data = null;
            document = null;
            return this;
        }

        public SVGData data() {
            return data;
        }

        public SVGDocument document() {
            return document;
        }

        public int width() {
            return width;
        }

        public int height() {
            return height;
        }

        public int pixelScale() {
            return pixelScale;
        }

        public int currentColor() {
            return currentColor;
        }

        public boolean currentColorSet() {
            return currentColorSet;
        }

        public boolean antialiasing() {
            return antialiasing;
        }

        public boolean linear() {
            return linear;
        }

        // null: the file as it is
        public SVGHandleValues handlesValues() {
            return handles;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Key))
                return false;
            Key key = (Key) other;
            return data == key.data && document == key.document && width == key.width && height == key.height
                    && pixelScale == key.pixelScale && currentColor == key.currentColor && currentColorSet == key.currentColorSet
                    && antialiasing == key.antialiasing && linear == key.linear && Objects.equals(handles, key.handles);
        }

        @Override
        public int hashCode() {
            // No allocation: looked up at each draw
            int hash = System.identityHashCode(data);
            hash = 31 * hash + System.identityHashCode(document);
            hash = 31 * hash + width;
            hash = 31 * hash + height;
            hash = 31 * hash + pixelScale;
            hash = 31 * hash + currentColor;
            hash = 31 * hash + (handles == null ? 0 : handles.hashCode());
            return 31 * hash + (currentColorSet ? 1 : 0) + (antialiasing ? 2 : 0) + (linear ? 4 : 0);
        }

        @Override
        public String toString() {
            return (data == null ? "?" : data.getDataName()) + ", " + width + " x " + height
                    + (pixelScale == 1 ? "" : ", " + pixelScale + " pixels per virtual pixel")
                    + (currentColorSet ? String.format(", color #%08X", currentColor) : "")
                    + (antialiasing ? "" : ", aliased") + (linear ? ", linear" : "")
                    + (handles == null ? "" : ", handles " + handles);
        }
    }
}
