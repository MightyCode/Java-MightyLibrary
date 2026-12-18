package io.github.mightycode.mightylib.graphics.renderer._2D.svg;

import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormats;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedRange;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.ViewCullBounds;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.Batches2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.ScreenPixels;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometryCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGradientTable;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGInstanceGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGInstanceOverrides;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.svg.ESVGPaintType;
import io.github.mightycode.mightylib.resources.svg.SVGData;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.scenes.camera.Camera;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.Direction;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector2f;
import org.joml.Vector2fc;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * A whole SVG file ({@link SVGData}) drawn as vectors: the fills, with a fringe of anti-aliasing, and the strokes of
 * its shapes, sent once per level of detail to the GPU (the shared geometry of the 2D batch); each draw of the file
 * writes only its table (the model, colors and flags of each shape) and one instance in the 2D batch (the renderers of
 * a file at a level and of the same state share a draw call), or draws that range alone when the batch is off. Main
 * thread.
 * <p>
 * Size: the size of the document (its pixels at 96 dpi, divided by the pixels per unit of the camera of the renderer,
 * read again at each draw: one pixel of the document is one virtual pixel at zoom 1) until {@link #setSize} is called,
 * in world units; the
 * {@code viewBox} of the file is stretched onto the size by its {@code preserveAspectRatio}. Reference point: the point
 * of the size at the position, the top left corner by default; position, rotation and scale through the methods of
 * {@link Renderer}.
 * <p>
 * The geometry is built on the workers at the level of detail of the size of the file on screen
 * ({@link PathDetail}: a new level at each factor 2 of the zoom or of the size), and shared by every renderer of the
 * file at that level. Until its first level is built nothing is drawn ({@link #isReady()}); while a new level builds,
 * the nearest level built is drawn. Colors: {@code currentColor} of the file is the color of
 * {@link #setCurrentColor} (the {@code color} property of the file by default, never applied to a gradient); linear
 * and radial gradients are computed per pixel, their colors interpolated on the sRGB values premultiplied by their
 * opacity (in their average color when the gradient table of the engine is full); the opacity of a group is
 * multiplied into each of its shapes (exact without overlap; where its shapes overlap, they blend twice). A stroke is
 * drawn as a fill of its outline, covered once where it overlaps itself (a {@code non-scaling-stroke} not clipped
 * keeps its width in pixels at every zoom instead). Clip paths cut the shapes in their geometry, with smooth edges.
 * Texts, images, markers, filters, masks and the clip path of a clip path are not drawn (reported by the WARNING of
 * the file).
 * <p>
 * Each element with an id can be moved, turned, scaled, faded, hidden, shown or recolored for this renderer only
 * through its handle ({@link #element}), without building a new geometry. A trim, a dash offset, a moved clip path or
 * a node moved under a clip path give this renderer its own geometry for the shapes they change: built on the main
 * thread at the draw after a change, drawn in the place of those shapes in the order of the file, given back by
 * {@link #unload()}.
 */
public final class SVGRenderer extends Renderer {
    private static final Vector4f REFERENCE_RANGE = new Vector4f(0, 0, 1, 1);
    // A smaller size draws nothing
    private static final float SMALLEST_SIZE = 1e-6f;

    private final SVGGeometryCache cache = MainAccess.engine().svgGeometries(Views.engine());
    private SVGData data;
    private SVGGeometryCache.Entry entry;

    private boolean sizeSet;
    private EDirection referenceDirection = EDirection.LeftUp;
    private final Vector2f referencePoint = new Vector2f();
    // 0xRRGGBBAA, when currentColorSet
    private int currentColor;
    private boolean currentColorSet;
    private float opacity = 1f;
    private boolean antialiasing = true;

    // The draw being made: its geometry, the transformation from the root of the file to the space of the model, the
    // rows of the model of each element
    private SVGGeometry geometry;
    private int askedLevel;
    private final Matrix3x2f viewport = new Matrix3x2f();
    private final Matrix3x2f inner = new Matrix3x2f();
    private final Matrix4f worldToClip = new Matrix4f();
    private float[] rows = new float[6 * 16];
    // The flags of an element in the table
    private static final int DRAWN = 1;
    private static final int FILL_REPLACED = 2;
    private static final int STROKE_REPLACED = 4;
    // The rows of the gradient table of the gradients of the geometry, null without gradients or when it was full
    private int[] gradientRows;
    // The two textures of the gradient table are on the units of the material
    private boolean gradientTableBound;
    // The handles of the elements, null until the first one is asked (the draw then stays as without)
    private SVGElementStates states;

    // The table of a draw (4 ints per texel, 3 texels per element), reused
    private int[] table = new int[12 * 16];
    // The shared geometry and the batches of the engine of its first draw alone (an engine per renderer): the
    // instance drawn alone is written in a buffer of the engine
    private SharedGeometry2D sharedGeometry;
    private Batches2D batches;

    // The instance geometry (the elements the handles change), null until one is needed; the geometry and version of
    // the overrides it was built for; its range of the shared geometry (rewritten in place at each build); the pieces
    // drawn in order, cut from the range of the level and from its own range by slices kept from one build to the
    // next (cut again in place: an animated trim allocates nothing)
    private SVGInstanceGeometry instance;
    private SVGGeometry instanceBuiltOn;
    private int instanceVersion;
    private SharedRange instanceRange;
    private SharedRange[] pieces = new SharedRange[0];
    private int pieceCount;
    private boolean instanceDrawn;
    // The last build not sent to the GPU (no memory for the shared geometry): the level drawn whole until the handles
    // change; warned once by renderer
    private boolean instanceSendFailed;
    private boolean instanceFailureWarned;
    private SharedRange slicedLevel;
    private SharedRange[] levelSlices = new SharedRange[0];
    private int levelSliceCount;
    private SharedRange slicedOwn;
    private SharedRange[] ownSlices = new SharedRange[0];
    private int ownSliceCount;

    /**
     * The SVG file of this name, among the resources of the engine of the current view (its fallback for an unknown
     * name, with a WARNING).
     *
     * @throws IllegalStateException when the engine has no loader of SVG files (SVGDataLoader)
     */
    public SVGRenderer(String name) {
        super(EngineResources.SVG_2D);
        setSVG(name);
    }

    /** The SVG file of this data, drawn once it is loaded. */
    public SVGRenderer(SVGData data) {
        super(EngineResources.SVG_2D);
        setSVG(data);
    }

    /** Draws the SVG file of this name instead (its fallback for an unknown name, with a WARNING). */
    public SVGRenderer setSVG(String name) {
        return setSVG(resources().getResourceOrFallback(SVGData.class, name));
    }

    /** Draws the SVG file of this data instead; the size follows its document unless {@link #setSize} was called. */
    public SVGRenderer setSVG(SVGData data) {
        if (data == null)
            throw new IllegalArgumentException("The SVG data of a renderer can't be null");
        this.data = data;
        entry = null;
        // Loaded already: its size at once (else at the first draw or prepare once loaded)
        followDocumentSize(drawnDocument());
        return this;
    }

    public SVGData getSVG() {
        return data;
    }

    /**
     * The size of the drawn file in world units: its viewBox is stretched onto it by its preserveAspectRatio. A
     * negative side mirrors the drawing.
     */
    public SVGRenderer setSize(float width, float height) {
        sizeSet = true;
        scale().set(width, height, 1f);
        applyModel();
        return this;
    }

    /**
     * The size follows the size of the document again (its width and height at 96 dpi, divided by the pixels per unit
     * of the camera of the renderer), the default.
     */
    public SVGRenderer setSizeToDocument() {
        sizeSet = false;
        followDocumentSize(drawnDocument());
        return this;
    }

    /**
     * In world units: the width of the document (divided by the pixels per unit of the camera) unless {@link #setSize}
     * was called, 1 until the file is loaded.
     */
    public float getWidth() {
        return scale().x;
    }

    /**
     * In world units: the height of the document (divided by the pixels per unit of the camera) unless
     * {@link #setSize} was called, 1 until the file is loaded.
     */
    public float getHeight() {
        return scale().y;
    }

    /** The point of the size placed at the position (LeftUp by default: the top left corner). */
    public SVGRenderer setReferenceDirection(EDirection reference) {
        if (reference == null || reference == EDirection.Undef)
            return this;
        referenceDirection = reference;
        referencePoint.set(Direction.DirectionToRangedVector(reference, REFERENCE_RANGE));
        return this;
    }

    /** The point of the size placed at the position, from (0, 0) the top left corner to (1, 1) the bottom right one. */
    public SVGRenderer setReferencePoint(float x, float y) {
        referencePoint.set(x, y);
        referenceDirection = Direction.RangedVectorToDirection(new Vector2f(x, y), REFERENCE_RANGE);
        return this;
    }

    public EDirection getReferenceDirection() {
        return referenceDirection;
    }

    /** Read only. */
    public Vector2fc getReferencePoint() {
        return referencePoint;
    }

    /**
     * The color of {@code currentColor} in the file (a copy; its alpha multiplied with the opacities of the file), to
     * tint an icon; null: the {@code color} property of the file (the default).
     */
    public SVGRenderer setCurrentColor(Color4f color) {
        currentColorSet = color != null;
        currentColor = color == null ? 0 : Pack(color.x, color.y, color.z, color.w);
        return this;
    }

    /** The color of currentColor, null for the color property of the file. A new object. */
    public Color4f getCurrentColor() {
        if (!currentColorSet)
            return null;
        return new Color4f(((currentColor >>> 24) & 0xFF) / 255f, ((currentColor >>> 16) & 0xFF) / 255f,
                ((currentColor >>> 8) & 0xFF) / 255f, (currentColor & 0xFF) / 255f);
    }

    /** Multiplied into the alpha of every color of the file, from 0 to 1 (1 by default). */
    public SVGRenderer setOpacity(float opacity) {
        if (!(opacity >= 0f && opacity <= 1f))
            throw new IllegalArgumentException("The opacity of an SVG renderer is from 0 to 1, not " + opacity);
        this.opacity = opacity;
        return this;
    }

    public float getOpacity() {
        return opacity;
    }

    /** Smooth edges (a fringe of one pixel), true by default; false: sharp edges. */
    public SVGRenderer setAntialiasing(boolean antialiasing) {
        this.antialiasing = antialiasing;
        return this;
    }

    public boolean isAntialiasing() {
        return antialiasing;
    }

    /**
     * The handle of the element of this id in the file (the same object at each call): its transformation, opacity,
     * visibility, colors, trim and dash offset for this renderer only; the id of a {@code <clipPath>} or of one of its
     * shapes gives a handle that moves the clip. It does nothing while the file has no element of this id (one WARNING
     * by document), and keeps its state when the file changes or is reloaded. Trims, dash offsets and moved clips are
     * one geometry by renderer: displayed several times in a frame, its handles changed in between, it shows the last
     * ones in all its draws of that frame.
     *
     * @throws IllegalArgumentException for a null or empty id
     */
    public SVGElementState element(String id) {
        if (id == null || id.isEmpty())
            throw new IllegalArgumentException("The id of an SVG element can't be null or empty");
        if (states == null)
            states = new SVGElementStates();
        return states.get(id);
    }

    /** True once a geometry of the current document of the file is built: from now on, something is drawn. */
    public boolean isReady() {
        SVGGeometryCache.Entry current = currentEntry();
        return current != null && current.isReady();
    }

    /**
     * Asks now, without drawing, the geometry of the level of detail of the current size on screen (built on the
     * workers), so that the first draw has it; nothing while the file is not loaded.
     */
    public SVGRenderer prepare() {
        SVGGeometryCache.Entry current = currentEntry();
        if (current == null)
            return this;
        followDocumentSize(current.document());
        if (states != null)
            states.prepare(current.document());
        if (computeInner(current.document()))
            current.prepare(level());
        return this;
    }

    /** The level of detail asked by the last draw ({@link PathDetail#level(float)} of pixels per unit of the file). */
    public int getDetailLevel() {
        return askedLevel;
    }

    /** The level of detail of the geometry drawn last: another one than asked while the asked one builds. */
    public int getDrawnDetailLevel() {
        return geometry == null ? askedLevel : geometry.level();
    }

    // The entry of the data drawn now: the data once loaded, its fallback when it failed, else none
    private SVGGeometryCache.Entry currentEntry() {
        SVGData drawn = drawnData();
        if (drawn == null)
            return null;
        if (entry == null || entry.data() != drawn || !entry.isCurrent())
            entry = cache.entry(drawn);
        return entry;
    }

    private SVGData drawnData() {
        if (data.document() != null)
            return data;
        if (data.hasFailed()) {
            SVGData fallback = resources().getFallback(SVGData.class);
            if (fallback != null && fallback.document() != null)
                return fallback;
        }
        return null;
    }

    private SVGDocument drawnDocument() {
        SVGData drawn = drawnData();
        return drawn == null ? null : drawn.document();
    }

    // The document in its pixels: divided by the pixels per unit of the camera, read again at each draw
    private void followDocumentSize(SVGDocument document) {
        if (sizeSet || document == null)
            return;
        float pixelsPerUnit = cameraPixelsPerUnit();
        float width = document.width() / pixelsPerUnit, height = document.height() / pixelsPerUnit;
        if (scale().x != width || scale().y != height) {
            scale().set(width, height, 1f);
            applyModel();
        }
    }

    /**
     * Chooses the geometry of the size on screen (the nearest one built while it builds), then draws it like any
     * renderer: written in the batch, or drawn alone. Nothing before the first geometry is built.
     */
    @Override
    public void display() {
        if (!isVisible())
            return;
        geometry = null;
        SVGGeometryCache.Entry current = currentEntry();
        if (current == null)
            return;
        followDocumentSize(current.document());
        if (!computeInner(current.document()))
            return;
        askedLevel = level();
        geometry = current.draw(askedLevel);
        if (geometry == null)
            return;
        if (states != null && states.update(geometry, current)) {
            // The handles changed the largest scale of an element: the level of that scale, asked in this frame (the
            // table of the nodes is the same at every level)
            int scaled = level();
            if (scaled != askedLevel) {
                askedLevel = scaled;
                SVGGeometry finer = current.draw(askedLevel);
                if (finer != null) {
                    geometry = finer;
                    states.update(geometry, current);
                }
            }
        }
        if (geometry.isEmpty())
            return;
        gradientRows = current.gradientRows(geometry);
        prepareInstance(current);
        useGradientTable();
        computeRows();
        super.display();
    }

    /*
     * The instance geometry of the handles brought to the geometry drawn now: built again (and its range sent again)
     * only when the geometry or what it is built from changed; given back when no element needs it
     */
    private void prepareInstance(SVGGeometryCache.Entry current) {
        instanceDrawn = false;
        if (states == null || states.overrides().instanceCount() == 0 || geometry.range() == null) {
            dropInstance();
            return;
        }
        SVGInstanceOverrides overrides = states.overrides();
        if (instanceBuiltOn != geometry || instanceVersion != overrides.version()) {
            if (instance == null)
                instance = new SVGInstanceGeometry();
            instanceRange = cache.buildInstance(geometry, overrides, states.matrices(), current.name(), gradientRows,
                    instance, instanceRange);
            instanceBuiltOn = geometry;
            instanceVersion = overrides.version();
            instanceSendFailed = instance.sendFailure() != null;
            if (instanceSendFailed) {
                pieceCount = 0;
                if (!instanceFailureWarned) {
                    instanceFailureWarned = true;
                    Logger.Warn(Logger.CATEGORY_RESOURCES, "SVG file " + current.name() + ": the instance geometry"
                            + " of a renderer is not on the GPU, drawn without its trims, dash offsets and moved"
                            + " clips: " + instance.sendFailure());
                }
            } else {
                cutPieces();
            }
        }
        instanceDrawn = !instanceSendFailed;
    }

    // The pieces in the order of the file: the range of the level around the runs replaced, the runs of its own range
    private void cutPieces() {
        pieceCount = 0;
        levelSliceCount = 0;
        ownSliceCount = 0;
        SharedRange shared = geometry.range();
        if (slicedLevel != shared) {
            Arrays.fill(levelSlices, null);
            slicedLevel = shared;
        }
        if (slicedOwn != instanceRange) {
            Arrays.fill(ownSlices, null);
            slicedOwn = instanceRange;
        }
        int position = 0;
        for (int run = 0; run < instance.runCount(); ++run) {
            int sharedFirst = instance.run(run, SVGInstanceGeometry.RUN_SHARED_FIRST_INDEX);
            if (sharedFirst > position)
                addPiece(shared, position, sharedFirst - position, false);
            int first = instance.run(run, SVGInstanceGeometry.RUN_FIRST_INDEX);
            int end = instance.run(run, SVGInstanceGeometry.RUN_END_INDEX);
            if (end > first && instanceRange != null)
                addPiece(instanceRange, first, end - first, true);
            position = instance.run(run, SVGInstanceGeometry.RUN_SHARED_END_INDEX);
        }
        if (position < shared.indexCount())
            addPiece(shared, position, shared.indexCount() - position, false);
    }

    // A slice of the range of the level or of its own range: the one of this place kept from the last build, cut again
    private void addPiece(SharedRange range, int first, int count, boolean own) {
        SharedRange[] slices = own ? ownSlices : levelSlices;
        int at = own ? ownSliceCount++ : levelSliceCount++;
        SharedRange slice;
        if (at < slices.length && slices[at] != null) {
            slice = slices[at];
            BatchAccess.sharedRanges().recut(slice, first, count);
        } else {
            slice = range.slice(first, count);
            if (at == slices.length)
                slices = Arrays.copyOf(slices, Math.max(4, slices.length * 2));
            slices[at] = slice;
            if (own)
                ownSlices = slices;
            else
                levelSlices = slices;
        }
        if (pieceCount == pieces.length)
            pieces = Arrays.copyOf(pieces, Math.max(4, pieces.length * 2));
        pieces[pieceCount++] = slice;
    }

    // No instance geometry: its range given back, the level drawn whole
    private void dropInstance() {
        if (instanceRange != null)
            cache.releaseInstance(instanceRange);
        instanceRange = null;
        // The geometry measured last not kept alive (a level dropped from the cache): the buffers stay for a new build
        if (instance != null)
            instance.forget();
        instanceBuiltOn = null;
        instanceDrawn = false;
        instanceSendFailed = false;
        Arrays.fill(pieces, 0, pieceCount, null);
        pieceCount = 0;
        Arrays.fill(ownSlices, null);
        Arrays.fill(levelSlices, null);
        slicedLevel = null;
        slicedOwn = null;
    }

    /*
     * The transformation from the user units of the root to the space of the model (the unit square of the size,
     * moved by the reference point): the viewBox fitted to the size, divided by it. False for a size of zero.
     */
    private boolean computeInner(SVGDocument document) {
        float width = Math.abs(scale().x), height = Math.abs(scale().y);
        if (width < SMALLEST_SIZE || height < SMALLEST_SIZE)
            return false;
        document.viewportTransform(width, height, viewport);
        inner.set(viewport.m00() / width, viewport.m01() / height, viewport.m10() / width, viewport.m11() / height,
                viewport.m20() / width - referencePoint.x, viewport.m21() / height - referencePoint.y);
        return true;
    }

    // The level of the pixels on screen per user unit of the root, along its most stretched direction
    private int level() {
        Camera camera = getReferenceCamera() != null ? getReferenceCamera() : Views.current().camera2D();
        float worldPerPixel = ScreenPixels.WorldPerPixel(camera, worldToClip);
        Matrix4fc model = modelMatrix();
        float a = model.m00() * inner.m00() + model.m10() * inner.m01();
        float b = model.m01() * inner.m00() + model.m11() * inner.m01();
        float c = model.m00() * inner.m10() + model.m10() * inner.m11();
        float d = model.m01() * inner.m10() + model.m11() * inner.m11();
        // An element scaled up by its handle stays smooth (the scale of the handles composed last)
        float handles = states == null ? 1f : states.largestScale();
        return PathDetail.level(LargestScale(a, b, c, d) * handles / worldPerPixel);
    }

    // The rows of the 2D affine model of each element: model x inner x the transformation of the element
    private void computeRows() {
        Matrix4fc model = modelMatrix();
        float f00 = model.m00() * inner.m00() + model.m10() * inner.m01();
        float f01 = model.m01() * inner.m00() + model.m11() * inner.m01();
        float f10 = model.m00() * inner.m10() + model.m10() * inner.m11();
        float f11 = model.m01() * inner.m10() + model.m11() * inner.m11();
        float f20 = model.m00() * inner.m20() + model.m10() * inner.m21() + model.m30();
        float f21 = model.m01() * inner.m20() + model.m11() * inner.m21() + model.m31();

        int count = geometry.elementCount();
        if (rows.length < count * 6)
            rows = new float[Math.max(count * 6, rows.length * 2)];
        if (states != null) {
            // The transformations moved by the handles
            float[] m = states.matrices();
            for (int i = 0; i < count; ++i) {
                int at = i * 6;
                rows[at] = f00 * m[at] + f10 * m[at + 1];
                rows[at + 1] = f00 * m[at + 2] + f10 * m[at + 3];
                rows[at + 2] = f00 * m[at + 4] + f10 * m[at + 5] + f20;
                rows[at + 3] = f01 * m[at] + f11 * m[at + 1];
                rows[at + 4] = f01 * m[at + 2] + f11 * m[at + 3];
                rows[at + 5] = f01 * m[at + 4] + f11 * m[at + 5] + f21;
            }
            return;
        }
        for (int i = 0; i < count; ++i) {
            Matrix3x2fc e = geometry.element(i).transform();
            rows[i * 6] = f00 * e.m00() + f10 * e.m01();
            rows[i * 6 + 1] = f00 * e.m10() + f10 * e.m11();
            rows[i * 6 + 2] = f00 * e.m20() + f10 * e.m21() + f20;
            rows[i * 6 + 3] = f01 * e.m00() + f11 * e.m01();
            rows[i * 6 + 4] = f01 * e.m10() + f11 * e.m11();
            rows[i * 6 + 5] = f01 * e.m20() + f11 * e.m21() + f21;
        }
    }

    /*
     * The textures of the gradient table on the units of the material (once, for every file: with or without
     * gradients, the files of a state share a series), its rows sent when they changed
     */
    private void useGradientTable() {
        if (gradientTableBound && gradientRows == null)
            return;
        SVGGradientTable gradientTable = SVGGradientTable.of(Views.engine().glResources());
        if (!gradientTableBound) {
            material().setTextureChannel(gradientTable.ramps(), SVGGradientTable.RAMP_UNIT);
            material().setTextureChannel(gradientTable.params(), SVGGradientTable.PARAMS_UNIT);
            gradientTableBound = true;
        }
        if (gradientRows != null)
            gradientTable.sync(cache.gradientRows());
    }

    // Drawn: shown by the file, or by the handles once there are some
    private boolean drawn(SVGGeometry.Element shape, int element) {
        return states == null ? shape.visibleInFile() : states.drawn(element);
    }

    // aGradient of a part: the row of its gradient + 1, 0 for a plain color (or a gradient without row, or a paint
    // replaced by a handle)
    private int gradientOf(SVGGeometry.Element shape, int element, int kind) {
        if (states != null && states.replaced(element, SVGGeometry.PaintsStroke(kind)))
            return 0;
        int gradient = shape.gradient(kind);
        return gradient >= 0 && gradientRows != null ? gradientRows[gradient] + 1 : 0;
    }

    // ---- 2D batch ----

    /**
     * Writes one instance of format {@link BatchFormats#SVG} over the geometry of the file on the GPU, with the table
     * of its elements (model, colors, drawn or not); drawn alone with a depth test, a model that is not a 2D affine
     * transformation, or a material of another format.
     */
    @Override
    protected boolean submitToBatch(DrawBatch2D batch) {
        if (isDepthTest() || !BatchGeometry2D.IsAffine2D(modelMatrix()))
            return false;

        int place = batchPlace(batch);
        if (place < 0 || batch.formatOf(place) != BatchFormats.SVG)
            return false;
        if (viewCulled(batch, place))
            return true;

        SharedRange range = geometry.range();
        // Not on the GPU (an engine without OpenGL): nothing to draw
        if (range == null)
            return true;
        int texels = fillTable();
        int state = batchState(place);
        if (!instanceDrawn) {
            int first = batch.beginShared(state, getLayer(), getSortDepth(), range, texels);
            batch.putTable(table, 0, texels);
            batch.putInt(first);
            batch.put(antialiasing ? 1f : 0f);
            batch.endDraw();
            return true;
        }
        // The pieces around the elements of its own geometry: the table written once, read by every piece
        for (int piece = 0; piece < pieceCount; ++piece) {
            int first = piece == 0 ? -1
                    : batch.beginSharedWithPreviousTable(state, getLayer(), getSortDepth(), pieces[piece]);
            if (first < 0) {
                first = batch.beginShared(state, getLayer(), getSortDepth(), pieces[piece], texels);
                batch.putTable(table, 0, texels);
            }
            batch.putInt(first);
            batch.put(antialiasing ? 1f : 0f);
            batch.endDraw();
        }
        return true;
    }

    /*
     * The rows of the table of this draw, SVGGeometry.TABLE_TEXELS per element: the rows of its model (float bits), its fill and
     * stroke colors, its flags (drawn, fill paint replaced, stroke paint replaced). Its texel count.
     */
    private int fillTable() {
        int count = geometry.elementCount();
        if (table.length < count * 12)
            table = new int[Math.max(count * 12, table.length * 2)];
        for (int element = 0; element < count; ++element) {
            SVGGeometry.Element shape = geometry.element(element);
            int row = element * 6;
            int at = element * 12;
            for (int k = 0; k < 6; ++k)
                table[at + k] = Float.floatToRawIntBits(rows[row + k]);
            table[at + 6] = color(shape, element, SVGGeometry.KIND_FILL,
                    gradientOf(shape, element, SVGGeometry.KIND_FILL));
            table[at + 7] = color(shape, element, SVGGeometry.KIND_STROKE,
                    gradientOf(shape, element, SVGGeometry.KIND_STROKE));
            int flags = drawn(shape, element) ? DRAWN : 0;
            if (states != null && states.replaced(element, false))
                flags |= FILL_REPLACED;
            if (states != null && states.replaced(element, true))
                flags |= STROKE_REPLACED;
            table[at + 8] = flags;
            table[at + 9] = 0;
            table[at + 10] = 0;
            table[at + 11] = 0;
        }
        return count * SVGGeometry.TABLE_TEXELS;
    }

    /*
     * The color of a part (0xRRGGBBAA): its paint (the color of a handle that replaces it; the color of this renderer
     * for currentColor when given; white for a gradient drawn by its row, the shader multiplies its ramp by it; else
     * its average color), its alpha multiplied by the opacities of the file and of this renderer, then by the tints
     * and opacities of the handles
     */
    private int color(SVGGeometry.Element shape, int element, int kind, int gradient) {
        boolean stroke = SVGGeometry.PaintsStroke(kind);
        int rgba = states != null && states.replaced(element, stroke) ? states.replacement(element, stroke)
                : gradient > 0 ? 0xFFFFFFFF
                : shape.type(kind) == ESVGPaintType.CURRENT_COLOR && currentColorSet ? currentColor
                : shape.color(kind);
        float alpha = (rgba & 0xFF) / 255f * shape.opacity(kind) * opacity;
        if (states == null)
            return (rgba & 0xFFFFFF00) | Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f);
        return Pack(((rgba >>> 24) & 0xFF) / 255f * states.factor(element, 0),
                ((rgba >>> 16) & 0xFF) / 255f * states.factor(element, 1),
                ((rgba >>> 8) & 0xFF) / 255f * states.factor(element, 2), alpha * states.factor(element, 3));
    }

    /*
     * The box of the vertices of the file moved into the space of the model, the strokes in user units included,
     * widened by the fringes and the strokes in pixels (times how much the model and the viewBox stretch one axis more
     * than the other)
     */
    @Override
    protected boolean viewCullBounds(ViewCullBounds out) {
        if (geometry == null || !geometry.hasBox())
            return false;
        // Widened by the elements the handles moved out of it, and by its own geometry (a clip moved away)
        boolean moved = states != null && states.boxMoved();
        float boxMinX = moved ? states.boxMinX() : geometry.minX();
        float boxMinY = moved ? states.boxMinY() : geometry.minY();
        float boxMaxX = moved ? states.boxMaxX() : geometry.maxX();
        float boxMaxY = moved ? states.boxMaxY() : geometry.maxY();
        float pixelMargin = geometry.pixelMargin();
        if (instanceDrawn && instance.hasBox()) {
            boxMinX = Math.min(boxMinX, instance.minX());
            boxMinY = Math.min(boxMinY, instance.minY());
            boxMaxX = Math.max(boxMaxX, instance.maxX());
            boxMaxY = Math.max(boxMaxY, instance.maxY());
            pixelMargin = Math.max(pixelMargin, instance.pixelMargin());
        }
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (int corner = 0; corner < 4; ++corner) {
            float x = (corner & 1) == 0 ? boxMinX : boxMaxX;
            float y = (corner & 2) == 0 ? boxMinY : boxMaxY;
            float localX = inner.m00() * x + inner.m10() * y + inner.m20();
            float localY = inner.m01() * x + inner.m11() * y + inner.m21();
            minX = Math.min(minX, localX);
            minY = Math.min(minY, localY);
            maxX = Math.max(maxX, localX);
            maxY = Math.max(maxY, localY);
        }
        out.local(minX, minY, maxX, maxY);

        Matrix4fc model = modelMatrix();
        float a = model.m00() * inner.m00() + model.m10() * inner.m01();
        float b = model.m01() * inner.m00() + model.m11() * inner.m01();
        float c = model.m00() * inner.m10() + model.m10() * inner.m11();
        float d = model.m01() * inner.m10() + model.m11() * inner.m11();
        float smallest = SmallestScale(a, b, c, d);
        float anisotropy = smallest > 0f ? LargestScale(a, b, c, d) / smallest : 1f;
        out.margin(0f, pixelMargin * anisotropy);
        return true;
    }

    // ---- Drawn alone ----

    /**
     * Draws the range of its geometry alone, as one instance, with the same table as in the batch (each piece in turn
     * around the shapes of its own geometry).
     */
    @Override
    public void draw() {
        SharedRange range = geometry.range();
        if (range == null)
            return;
        int texels = fillTable();
        if (sharedGeometry == null) {
            sharedGeometry = SharedGeometry2D.of(Views.engine());
            batches = Batches2D.of(Views.engine());
        }
        int count = instanceDrawn ? pieceCount : 1;
        for (int piece = 0; piece < count; ++piece) {
            ByteBuffer one = batches.aloneInstances(BatchFormats.SVG.instanceBytes());
            one.putInt(0).putFloat(antialiasing ? 1f : 0f).flip();
            sharedGeometry.drawAlone(instanceDrawn ? pieces[piece] : range, one, 1, table, texels);
        }
    }

    /**
     * Frees its material and gives back the range of its own geometry (a trim, a dash offset, a clip moved); the
     * geometries of the file stay in the cache of the engine.
     */
    @Override
    public void unload() {
        gradientTableBound = false;
        dropInstance();
        super.unload();
    }

    private static int Pack(float red, float green, float blue, float alpha) {
        return (Byte(red) << 24) | (Byte(green) << 16) | (Byte(blue) << 8) | Byte(alpha);
    }

    private static int Byte(float value) {
        return Math.round(Math.max(0f, Math.min(1f, value)) * 255f);
    }

    // Singular values of the 2D linear map (a b; c d as columns (a, b) and (c, d))
    private static float LargestScale(float a, float b, float c, float d) {
        double sum = (double) a * a + (double) b * b + (double) c * c + (double) d * d;
        double determinant = (double) a * d - (double) b * c;
        double root = Math.sqrt(Math.max(sum * sum - 4 * determinant * determinant, 0));
        return (float) Math.sqrt(0.5 * (sum + root));
    }

    private static float SmallestScale(float a, float b, float c, float d) {
        double sum = (double) a * a + (double) b * b + (double) c * c + (double) d * d;
        double determinant = (double) a * d - (double) b * c;
        double root = Math.sqrt(Math.max(sum * sum - 4 * determinant * determinant, 0));
        return (float) Math.sqrt(Math.max(0.5 * (sum - root), 0));
    }
}
