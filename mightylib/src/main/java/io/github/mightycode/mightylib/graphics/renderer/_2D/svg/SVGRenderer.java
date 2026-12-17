package io.github.mightycode.mightylib.graphics.renderer._2D.svg;

import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.graphics.renderer.Mesh;
import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormats;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.ViewCullBounds;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.StrokeGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.ScreenPixels;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometryCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGradientTable;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.svg.ESVGPaintType;
import io.github.mightycode.mightylib.resources.svg.SVGData;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.scenes.camera.Camera;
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

import java.util.Arrays;

/**
 * A whole SVG file ({@link SVGData}) drawn as vectors: the fills, with a fringe of anti-aliasing, and the strokes of
 * its shapes, written in the 2D batch in one draw (renderers of SVG files of the same state share a draw call), or
 * drawn alone with the same vertices when the batch is off. Main thread.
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
 * through its handle ({@link #element}), without building a new geometry.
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
    // The rows of the gradient table of the gradients of the geometry, null without gradients or when it was full
    private int[] gradientRows;
    // The two textures of the gradient table are on the units of the material
    private boolean gradientTableBound;
    // The handles of the elements, null until the first one is asked (the draw then stays as without)
    private SVGElementStates states;

    // Drawn alone: a mesh of its own made at its first draw, sent again when what it shows changes
    private Mesh mesh;
    private int[] vbos;
    private SVGGeometry meshGeometry;
    // The rows of the elements sent last (meshRowCount values)
    private float[] meshRows = new float[0];
    private int meshRowCount = -1;
    private boolean meshColorSet;
    private int meshColor;
    private float meshOpacity;
    private boolean meshAntialiasing;
    private int meshStatesVersion;
    private float[] meshBases, meshExtrusions, meshCoverages, meshPaints, meshModel0, meshModel1, meshStrokes;
    private int[] meshColors, meshGradients, meshIndices;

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
     * visibility and colors for this renderer only. It does nothing while the file has no element of this id (one
     * WARNING by document), and keeps its state when the file changes or is reloaded.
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
        useGradientTable();
        computeRows();
        super.display();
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
        SVGGradientTable table = SVGGradientTable.of(Views.engine().glResources());
        if (!gradientTableBound) {
            material().setTextureChannel(table.ramps(), SVGGradientTable.RAMP_UNIT);
            material().setTextureChannel(table.params(), SVGGradientTable.PARAMS_UNIT);
            gradientTableBound = true;
        }
        if (gradientRows != null)
            table.sync(cache.gradientRows());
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
     * Writes every part of the geometry in one draw of format {@link BatchFormats#SVG}; drawn alone with a depth test,
     * a model that is not a 2D affine transformation, or a material of another format.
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

        int state = batchState(place);
        batch.beginDraw(state, getLayer(), getSortDepth());
        writeBatchDraw(batch);
        batch.endDraw();
        return true;
    }

    private void writeBatchDraw(DrawBatch2D batch) {
        float[] bases = geometry.bases();
        float[] extrusions = geometry.extrusions();
        float[] coverages = geometry.coverages();
        int[] indices = geometry.indices();
        float antialiased = antialiasing ? 1f : 0f;
        int written = 0;
        for (int part = 0; part < geometry.partCount(); ++part) {
            int kind = geometry.part(part, SVGGeometry.PART_KIND);
            int element = geometry.part(part, SVGGeometry.PART_ELEMENT);
            SVGGeometry.Element shape = geometry.element(element);
            // Hidden, or nothing covered: not written (drawn alone, its fragments are all discarded)
            if (!drawn(shape, element))
                continue;
            int gradient = gradientOf(shape, element, kind);
            int color = color(shape, element, kind, gradient);
            if ((color & 0xFF) == 0)
                continue;

            float unit = kind == SVGGeometry.KIND_STROKE && shape.nonScalingStroke() ? 1f : 0f;
            float width = kind == SVGGeometry.KIND_STROKE ? shape.strokeWidth() : 0f;
            float shaderKind = SVGGeometry.ShaderKind(kind);
            int row = element * 6;
            int first = geometry.part(part, SVGGeometry.PART_FIRST_VERTEX);
            int count = geometry.part(part, SVGGeometry.PART_VERTEX_COUNT);
            int extra = geometry.part(part, SVGGeometry.PART_FIRST_EXTRA);
            for (int v = 0; v < count; ++v) {
                batch.put(bases[(first + v) * 2], bases[(first + v) * 2 + 1]);
                if (extra < 0) {
                    batch.put(0f, 0f, 0f, 0f);
                    batch.put(0f, 0f, -1f, StrokeGeometry.NO_LIMIT);
                } else {
                    int at = (extra + v) * 4;
                    batch.put(extrusions[at], extrusions[at + 1], extrusions[at + 2], extrusions[at + 3]);
                    batch.put(coverages[at], coverages[at + 1], coverages[at + 2], coverages[at + 3]);
                }
                batch.put(shaderKind, unit);
                batch.put(rows[row], rows[row + 1], rows[row + 2]);
                batch.put(rows[row + 3], rows[row + 4], rows[row + 5]);
                batch.putInt(color);
                batch.put(width, antialiased);
                batch.putInt(gradient);
            }
            int firstIndex = geometry.part(part, SVGGeometry.PART_FIRST_INDEX);
            int indexCount = geometry.part(part, SVGGeometry.PART_INDEX_COUNT);
            for (int i = firstIndex; i < firstIndex + indexCount; ++i)
                batch.index(written + indices[i]);
            written += count;
        }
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
        // Widened by the elements the handles moved out of it
        boolean moved = states != null && states.boxMoved();
        float boxMinX = moved ? states.boxMinX() : geometry.minX();
        float boxMinY = moved ? states.boxMinY() : geometry.minY();
        float boxMaxX = moved ? states.boxMaxX() : geometry.maxX();
        float boxMaxY = moved ? states.boxMaxY() : geometry.maxY();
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
        out.margin(0f, geometry.pixelMargin() * anisotropy);
        return true;
    }

    // ---- Drawn alone ----

    /**
     * Draws the same vertices as in the batch with a mesh of its own, sent again when what it shows changes: all of
     * them for a new geometry, else only the models, colors and widths (a file that moves or is tinted) and, with
     * handles, the gradients.
     */
    @Override
    public void draw() {
        if (mesh == null)
            createMesh();
        int elementRows = geometry.elementCount() * 6;
        int statesVersion = states == null ? 0 : states.version();
        if (meshGeometry != geometry || meshOpacity != opacity || meshAntialiasing != antialiasing
                || meshColorSet != currentColorSet || meshColor != currentColor || meshRowCount != elementRows
                || meshStatesVersion != statesVersion
                || !Arrays.equals(meshRows, 0, elementRows, rows, 0, elementRows)) {
            fillMesh(meshGeometry != geometry);
            meshStatesVersion = statesVersion;
            meshGeometry = geometry;
            meshOpacity = opacity;
            meshAntialiasing = antialiasing;
            meshColorSet = currentColorSet;
            meshColor = currentColor;
            // The rows kept in an array that only grows: a moving file allocates nothing per frame
            if (meshRows.length < elementRows)
                meshRows = new float[Math.max(elementRows, meshRows.length * 2)];
            System.arraycopy(rows, 0, meshRows, 0, elementRows);
            meshRowCount = elementRows;
        }
        mesh.bind();
        mesh.draw();
    }

    private void createMesh() {
        mesh = new Mesh(true);
        mesh.retain();
        vbos = new int[9];
        vbos[0] = mesh.addVboFloat(0, new float[0], 2, Mesh.DYNAMIC_STORE);
        vbos[1] = mesh.addVboFloat(1, new float[0], 4, Mesh.DYNAMIC_STORE);
        vbos[2] = mesh.addVboFloat(2, new float[0], 4, Mesh.DYNAMIC_STORE);
        vbos[3] = mesh.addVboFloat(3, new float[0], 2, Mesh.DYNAMIC_STORE);
        vbos[4] = mesh.addVboFloat(4, new float[0], 3, Mesh.DYNAMIC_STORE);
        vbos[5] = mesh.addVboFloat(5, new float[0], 3, Mesh.DYNAMIC_STORE);
        vbos[6] = mesh.addVboInt(6, new int[0], 1, Mesh.DYNAMIC_STORE);
        vbos[7] = mesh.addVboFloat(7, new float[0], 2, Mesh.DYNAMIC_STORE);
        vbos[8] = mesh.addVboInt(8, new int[0], 1, Mesh.DYNAMIC_STORE);
        mesh.setEboStorage(Mesh.DYNAMIC_STORE);
    }

    /*
     * The values the batch would write, every part included, into the vertex buffers of the mesh; the bases,
     * extrusions, coverages, kinds and indices only for a new geometry (they depend on nothing else)
     */
    private void fillMesh(boolean newGeometry) {
        int count = geometry.vertexCount();
        if (meshBases == null || meshBases.length != count * 2) {
            meshBases = new float[count * 2];
            meshExtrusions = new float[count * 4];
            meshCoverages = new float[count * 4];
            meshPaints = new float[count * 2];
            meshModel0 = new float[count * 3];
            meshModel1 = new float[count * 3];
            meshStrokes = new float[count * 2];
            meshColors = new int[count];
            meshGradients = new int[count];
        }
        if (meshIndices == null || meshIndices.length != geometry.indexCount())
            meshIndices = new int[geometry.indexCount()];

        float[] bases = geometry.bases();
        float[] extrusions = geometry.extrusions();
        float[] coverages = geometry.coverages();
        int[] indices = geometry.indices();
        float antialiased = antialiasing ? 1f : 0f;
        // Without handles the gradient of a vertex depends on the geometry only
        boolean writeGradients = newGeometry || states != null;
        for (int part = 0; part < geometry.partCount(); ++part) {
            int kind = geometry.part(part, SVGGeometry.PART_KIND);
            int element = geometry.part(part, SVGGeometry.PART_ELEMENT);
            SVGGeometry.Element shape = geometry.element(element);
            int gradient = gradientOf(shape, element, kind);
            // Hidden: no alpha, its fragments discarded
            int color = drawn(shape, element) ? color(shape, element, kind, gradient) : 0;
            float unit = kind == SVGGeometry.KIND_STROKE && shape.nonScalingStroke() ? 1f : 0f;
            float width = kind == SVGGeometry.KIND_STROKE ? shape.strokeWidth() : 0f;
            int row = element * 6;
            int first = geometry.part(part, SVGGeometry.PART_FIRST_VERTEX);
            int vertices = geometry.part(part, SVGGeometry.PART_VERTEX_COUNT);
            int extra = geometry.part(part, SVGGeometry.PART_FIRST_EXTRA);
            for (int v = first; v < first + vertices; ++v) {
                if (newGeometry) {
                    meshBases[v * 2] = bases[v * 2];
                    meshBases[v * 2 + 1] = bases[v * 2 + 1];
                    for (int k = 0; k < 4; ++k) {
                        meshExtrusions[v * 4 + k] = extra < 0 ? 0f : extrusions[(extra + v - first) * 4 + k];
                        meshCoverages[v * 4 + k] = extra < 0 ? FillCoverage(k)
                                : coverages[(extra + v - first) * 4 + k];
                    }
                    meshPaints[v * 2] = SVGGeometry.ShaderKind(kind);
                    meshPaints[v * 2 + 1] = unit;
                }
                // Its rows stay those of the geometry while it is held; a handle may replace the paint
                if (writeGradients)
                    meshGradients[v] = gradient;
                meshModel0[v * 3] = rows[row];
                meshModel0[v * 3 + 1] = rows[row + 1];
                meshModel0[v * 3 + 2] = rows[row + 2];
                meshModel1[v * 3] = rows[row + 3];
                meshModel1[v * 3 + 1] = rows[row + 4];
                meshModel1[v * 3 + 2] = rows[row + 5];
                meshColors[v] = color;
                meshStrokes[v * 2] = width;
                meshStrokes[v * 2 + 1] = antialiased;
            }
            if (newGeometry) {
                int firstIndex = geometry.part(part, SVGGeometry.PART_FIRST_INDEX);
                int indexCount = geometry.part(part, SVGGeometry.PART_INDEX_COUNT);
                for (int i = firstIndex; i < firstIndex + indexCount; ++i)
                    meshIndices[i] = first + indices[i];
            }
        }

        if (newGeometry) {
            mesh.updateVbo(meshBases, vbos[0]);
            mesh.updateVbo(meshExtrusions, vbos[1]);
            mesh.updateVbo(meshCoverages, vbos[2]);
            mesh.updateVbo(meshPaints, vbos[3]);
            mesh.setEbo(meshIndices);
        }
        if (writeGradients)
            mesh.updateVbo(meshGradients, vbos[8]);
        mesh.updateVbo(meshModel0, vbos[4]);
        mesh.updateVbo(meshModel1, vbos[5]);
        mesh.updateVbo(meshColors, vbos[6]);
        mesh.updateVbo(meshStrokes, vbos[7]);
    }

    // The coverage of a vertex of a fill: inside along, no limit
    private static float FillCoverage(int component) {
        return component == 2 ? -1f : component == 3 ? StrokeGeometry.NO_LIMIT : 0f;
    }

    /** Frees its mesh (drawn alone), then its material; the geometries stay in the cache of the engine. */
    @Override
    public void unload() {
        if (mesh != null) {
            mesh.release();
            mesh = null;
            // A mesh made again is filled entirely
            meshGeometry = null;
            meshRowCount = -1;
        }
        gradientTableBound = false;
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
