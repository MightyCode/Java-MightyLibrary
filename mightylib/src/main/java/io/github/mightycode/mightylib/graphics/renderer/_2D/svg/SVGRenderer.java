package io.github.mightycode.mightylib.graphics.renderer._2D.svg;

import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.graphics.renderer.ITintable;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer.internal.RendererAccess;
import io.github.mightycode.mightylib.graphics.renderer.Mesh;
import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormats;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedRange;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.ViewCullBounds;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.Batches2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.CropRegion;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.ScreenPixels;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGColors;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometryCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.ISVGImageSource;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGradientMath;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGradientRows;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGradientTable;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGInstanceGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGInstanceOverrides;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGImageAim;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGImageTable;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.NineSlice;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureImage;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureSteps;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTimeline;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTimelineState;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.svg.ESVGPaintType;
import io.github.mightycode.mightylib.resources.svg.SVGData;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.resources.svg.SVGGradient;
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
import java.util.function.Supplier;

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
 * keeps its width in virtual pixels at every zoom instead). Clip paths cut the shapes in their geometry, with smooth
 * edges. Texts, images, markers, filters, masks and the clip path of a clip path are not drawn (reported by the
 * WARNING of the file).
 * <p>
 * Each element with an id can be moved, turned, scaled, faded, hidden, shown or recolored for this renderer only
 * through its handle ({@link #element}), without building a new geometry. A trim, a dash offset, a moved clip path or
 * a node moved under a clip path give this renderer its own geometry for the shapes they change: built on the main
 * thread at the draw after a change, drawn in the place of those shapes in the order of the file, given back by
 * {@link #unload()}.
 * <p>
 * In {@link ESVGDrawMode#TEXTURE} ({@link #setDrawMode}), the file is drawn as an image made in a texture of the
 * engine at the size drawn on screen (steps of a factor sqrt(2), or {@link #setTextureSize}), shared by the renderers
 * of the file at that size, color and anti-aliasing while none of their handles is changed (else an image of its own,
 * made again when a handle changes), then drawn as one textured quad: hundreds of files cost a draw call per page of
 * the atlas, and the opacity of a group is exact where its shapes overlap. The image is made at the start of the next
 * rendering, within a budget of pixels per frame ({@code EngineConfig.setSVGTextureRasterBudget}); until it is made,
 * the renderer draws in vector.
 */
public final class SVGRenderer extends Renderer implements ITintable {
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
    private final Color4f tint = new Color4f(1f, 1f, 1f, 1f);
    private boolean tinted;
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
    // The rows of its own for the gradients the file animates, on the geometry they were taken for: by painted
    // gradient its row + 1 (0: not animated, or no row left); written again when the pose of the gradients changes
    private SVGGradientRows.Owned ownRows;
    private SVGGeometry ownRowsGeometry;
    private int[] ownRowOf = new int[0];
    private long ownRowsStamp;
    private boolean ownRowsWritten;
    // Refused by a full table: asked again once rows have become free (SVGGradientRows.freedVersion)
    private boolean ownRowsMissing;
    private int ownRowsMissedVersion;
    private boolean gradientsAnimated;
    private final SVGGradientMath.Scratch gradientScratch = new SVGGradientMath.Scratch();
    // The handles of the elements, null until the first one is asked or the file is animated (the draw then stays as
    // without)
    private SVGElementStates states;
    // The play of the animations of the file, its time on the game clock of the engine of the renderer
    private final SVGAnimationPlayer animation = new SVGAnimationPlayer(cache.animations(),
            GameClock(Views.engine()), this::documentTimeline);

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
    // The finest level asked: lowered below a level whose instance geometry dropped a fill
    private final SVGLevelCeiling instanceCeiling = new SVGLevelCeiling();
    // Zoomed deep: the region of the view chosen at each draw, the last region drawn (drawn while the next builds)
    private final CropRegion regionChoice = new CropRegion();
    private SVGGeometry previousRegion;
    private final Matrix4f rootToClip = new Matrix4f();
    private final Matrix4f innerMatrix = new Matrix4f();
    private final float[] documentBox = new float[4];
    private SharedRange slicedLevel;
    private SharedRange[] levelSlices = new SharedRange[0];
    private int levelSliceCount;
    private SharedRange slicedOwn;
    private SharedRange[] ownSlices = new SharedRange[0];
    private int ownSliceCount;

    // ---- Texture mode ----
    private ESVGDrawMode drawMode = ESVGDrawMode.VECTOR;
    private final SVGTextureCache textures = MainAccess.engine().svgTextures(Views.engine());
    // Created at the first draw in texture mode (bounded by the largest texture)
    private SVGTextureSteps steps;
    private int fixedTextureWidth, fixedTextureHeight;
    private final SVGTextureImage.Key sharedKey = new SVGTextureImage.Key();
    // The shared image this renderer holds (retained in the cache), null when none
    private SVGTextureImage sharedImage;
    // The image of its own while a handle is changed, and its key (set at each draw)
    private SVGTextureImage ownImage;
    private final SVGTextureImage.Key ownKey = new SVGTextureImage.Key();
    private OwnSource ownSource;
    // The image drawn by the last draw, null when drawn in vector
    private SVGTextureImage drawnImage;
    // The geometry of the last draw (the base of an image of its own)
    private SVGGeometry lastGeometry;
    // Whether the last draw in texture mode could be an image: not out of the view nor zoomed deep into the document
    private boolean imageable;
    // The material of the page drawn with instead of its own (RendererAccess), null in vector
    private Material pageMaterial;
    private final Color4f quadTint = new Color4f(1f, 1f, 1f, 1f);
    // Whether it holds the opacity and the tint of now, in the color space of the last draw
    private boolean quadTintCurrent;
    private boolean quadTintLinear;
    // The quad drawn alone, made at its first draw
    private Mesh quadMesh;
    private int quadPositions, quadTexCoords, quadRegions;
    private final float[] quadLocal = new float[8];
    private final float[] quadUV = new float[8];
    private final float[] quadRegion = new float[16];
    private static final int[] QUAD_INDICES = {0, 3, 2, 0, 2, 1};

    // Nine-slice in texture mode: margins in user units of the root, its parts (size space: world units of the size,
    // y down), drawn alone by a mesh of the nine parts (an absent part: a quad of zero area)
    private boolean nineSlice;
    private float sliceLeft, sliceTop, sliceRight, sliceBottom;
    private boolean sliceInVectorWarned;
    // The image is drawn in nine parts at this draw (texture mode, a nine-slice, an image chosen)
    private boolean slicing;
    private final NineSlice slices = new NineSlice();
    private final float[] sliceLocal = new float[NineSlice.MAX_PARTS * 8];
    private final float[] sliceUV = new float[NineSlice.MAX_PARTS * 8];
    private final float[] sliceRegion = new float[NineSlice.MAX_PARTS * 16];
    private Mesh sliceMesh;
    private int slicePositions, sliceTexCoords, sliceRegions;
    private static final int[] SLICE_INDICES = SliceIndices();
    // The aim of the image asked or made
    private final SVGImageAim aim = new SVGImageAim();
    // Told by the handles when one changes: the image of its own asked for the next rendering
    private final Runnable handleChanged = this::onHandleChanged;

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
        previousRegion = null;
        releaseImages();
        // The rows of its own of the gradients of the previous file: back to the table, even if it is not drawn again
        releaseOwnRows();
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
        quadTintCurrent = false;
        return this;
    }

    public float getOpacity() {
        return opacity;
    }

    /**
     * Multiplies every color of the file, gradients included, by this color (sRGB, copied; white: unchanged), over the
     * tints of its elements ({@link SVGElementState#setTint}); its alpha with the opacity. The image of the texture
     * mode is not made again.
     */
    @Override
    public SVGRenderer setTint(Color4f color) {
        tint.set(color);
        tinted = tint.x != 1f || tint.y != 1f || tint.z != 1f || tint.w != 1f;
        quadTintCurrent = false;
        return this;
    }

    /** See {@link #setTint}: not to be modified. */
    public Color4f getTint() {
        return tint;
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
        if (states == null) {
            states = new SVGElementStates();
            states.setListener(handleChanged);
        }
        return states.get(id);
    }

    /**
     * The play of the animations written in the file (SMIL: {@code <animate>}, {@code <set>},
     * {@code <animateTransform>}, {@code <animateMotion>}), the same object at each call, never null: it has nothing
     * to play when the file has no animation. It starts at the first draw (autoplay); its values are the pose of the
     * file under the handles of {@link #element(String)}.
     */
    public SVGAnimationPlayer animation() {
        return animation;
    }

    // The timeline of the document drawn, null while it loads: begin(id) works before the first draw
    private SVGTimeline documentTimeline() {
        SVGGeometryCache.Entry current = currentEntry();
        return current == null ? null : current.timeline();
    }

    private static Supplier<IClock> GameClock(Engine engine) {
        return () -> engine.time().game();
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
        if (computeInner(current.document())) {
            int level = level(current);
            // Zoomed deep: the level drawn while the region of the first draw builds (but for an image, made from the
            // whole level)
            // The surface of the view: outside its drawing, the viewport is the one of the window
            int pixelsPerVirtualPixel = Views.current().context().getWindow().getInfo().getSurfaceScale();
            CropRegion.EKind region = chooseRegion(current, level, pixelsPerVirtualPixel);
            boolean whole = region == CropRegion.EKind.WHOLE
                    || (drawMode == ESVGDrawMode.TEXTURE && canBeImage(region));
            current.prepare(whole ? level : regionChoice.fallback(), pixelsPerVirtualPixel);
        }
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

    /**
     * Draws in vector (the default) or through an image made in a texture ({@link ESVGDrawMode}), changed at any time
     * (handles, culling, layer and sort depth unchanged); back in vector, the image of its own is given back. In
     * texture mode, a renderer whose handles trim, move the dashes or move a clip path is drawn in vector while they
     * do: the image would not show them. A renderer whose image would be over 4096 pixels on a side, or that is far
     * larger than the view, is drawn in vector too: sharp, but the opacity of a group is then multiplied into each of
     * its shapes, which shows where they overlap. An image of a fixed size ({@link #setTextureSize}) or in nine-slice
     * ({@link #setNineSlice}) is kept instead, stretched.
     */
    public SVGRenderer setDrawMode(ESVGDrawMode mode) {
        if (mode == null)
            throw new IllegalArgumentException("The draw mode of an SVG renderer can't be null");
        if (mode == drawMode)
            return this;
        drawMode = mode;
        if (mode == ESVGDrawMode.VECTOR) {
            releaseImages();
            drawnImage = null;
        }
        return this;
    }

    public ESVGDrawMode getDrawMode() {
        return drawMode;
    }

    /**
     * Fixes the size of the image in texture mode, in pixels of the image (both at least 1; beyond the largest texture
     * of the GPU, it is bounded): stretched onto the size of the renderer, never made again on a zoom. By default the
     * size follows the size drawn on screen by steps ({@link #clearTextureSize}). A {@code non-scaling-stroke} is
     * stretched with the image.
     *
     * @throws IllegalArgumentException for a side under 1
     */
    public SVGRenderer setTextureSize(int width, int height) {
        if (width < 1 || height < 1)
            throw new IllegalArgumentException("The size of an SVG texture must be at least 1 x 1: " + width + " x "
                    + height);
        fixedTextureWidth = width;
        fixedTextureHeight = height;
        if (steps != null)
            steps.setFixedSize(width, height);
        return this;
    }

    /** The size of the image follows the size drawn on screen again (steps of a factor sqrt(2)), the default. */
    public SVGRenderer clearTextureSize() {
        fixedTextureWidth = fixedTextureHeight = 0;
        if (steps != null)
            steps.clearFixedSize();
        return this;
    }

    /**
     * In texture mode, the image is drawn in nine-slice: made at the size of the document (on screen), its corners
     * kept at that size, its edges and center stretched to the size of the renderer. Margins in user units of the
     * root, from the sides of the viewBox (SVGDocument.nineSliceMargins reads them from a {@code <rect>} of the
     * file). An image at most 4096 pixels on a side, stretched beyond. In vector mode the file is stretched as
     * without it (a WARNING once by renderer).
     */
    public SVGRenderer setNineSlice(float left, float top, float right, float bottom) {
        nineSlice = true;
        sliceLeft = Math.max(0, left);
        sliceTop = Math.max(0, top);
        sliceRight = Math.max(0, right);
        sliceBottom = Math.max(0, bottom);
        return this;
    }

    /** Drawn stretched again, in texture as in vector. */
    public SVGRenderer clearNineSlice() {
        nineSlice = false;
        return this;
    }

    public boolean isNineSlice() {
        return nineSlice;
    }

    /** In pixels: the width of the image drawn by the last draw, 0 when drawn in vector. */
    public int getTextureWidth() {
        return drawnImage == null ? 0 : drawnImage.width();
    }

    /** In pixels: the height of the image drawn by the last draw, 0 when drawn in vector. */
    public int getTextureHeight() {
        return drawnImage == null ? 0 : drawnImage.height();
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
        drawnImage = null;
        slicing = false;
        SVGGeometryCache.Entry current = currentEntry();
        if (current == null)
            return;
        followDocumentSize(current.document());
        if (!computeInner(current.document()))
            return;
        askedLevel = level(current);
        geometry = drawAt(current, askedLevel);
        if (geometry == null)
            return;
        animate(current);
        if (states != null && states.update(geometry, current)) {
            // The handles changed the largest scale of an element: the level of that scale, asked in this frame (the
            // table of the nodes is the same at every level)
            int scaled = level(current);
            if (scaled != askedLevel) {
                askedLevel = scaled;
                SVGGeometry finer = drawAt(current, askedLevel);
                if (finer != null) {
                    geometry = finer;
                    states.update(geometry, current);
                }
            }
        }
        // Nothing drawn by the file, unless its animations draw (a circle of radius 0 that grows): their geometry
        if (geometry.isEmpty() && !hasInstanceElements())
            return;
        lastGeometry = geometry;
        if (drawMode == ESVGDrawMode.TEXTURE && (hasInstanceElements() || gradientsAnimated)) {
            // A trim, a dash offset, a moved clip, a shape or a gradient animated by the file: the image would not
            // show them, drawn in vector (exact) until nothing changes the geometry; the image of its own given back
            releaseOwnImage();
        } else if (drawMode == ESVGDrawMode.TEXTURE && !imageable) {
            // Drawn as in vector mode; out of the view, its image is kept for its return
            if (regionChoice.kind() != CropRegion.EKind.OUTSIDE)
                letImagesGo();
        } else if (drawMode == ESVGDrawMode.TEXTURE) {
            // No element of its own geometry left: its range given back (drawn in vector until the image is made)
            dropInstance();
            // In nine-slice, the image of the file at the size of its document
            if (nineSlice)
                computeSliceInner(current.document());
            if (chooseImage(current)) {
                slicing = nineSlice;
                releaseOwnRows();
                useMaterialOf(drawnImage);
                super.display();
                return;
            }
            if (nineSlice)
                computeInner(current.document());
            // Waiting for its image, not one too large for an image
            if (imageable)
                textures.countFallback();
        } else if (nineSlice && !sliceInVectorWarned) {
            sliceInVectorWarned = true;
            Logger.Warn(Logger.CATEGORY_RESOURCES, "SVG file " + current.name() + ": a nine-slice is drawn in texture"
                    + " mode only (setDrawMode(TEXTURE)); stretched in vector");
        }
        useMaterialOf(null);
        gradientRows = current.gradientRows(geometry);
        prepareInstance(current);
        prepareOwnRows(current);
        useGradientTable();
        computeRows();
        super.display();
    }

    /*
     * The geometry to draw at the level: the whole level, or zoomed deep into the document the region of the view
     * (its previous region if it covers the view, else the fallback level, drawn while it builds; for a view out of the
     * document, the level built nearest to the fallback one, nothing asked but the fallback level when none is built).
     * In texture mode, the whole level for an image (of the whole document); the same regions as in vector mode when
     * no image is asked (imageable): a file far larger than the view, seen or not, would make a giant one
     */
    private SVGGeometry drawAt(SVGGeometryCache.Entry current, int level) {
        int ceiling = instanceCeiling.of(current);
        int pixelsPerVirtualPixel = ScreenPixels.PerVirtualPixel();
        CropRegion.EKind region = chooseRegion(current, level, pixelsPerVirtualPixel);
        if (drawMode == ESVGDrawMode.TEXTURE) {
            imageable = canBeImage(region);
            if (imageable)
                return current.draw(level, ceiling, pixelsPerVirtualPixel);
        }
        switch (region) {
            case REGION: {
                SVGGeometry drawn = current.drawRegion(level, regionChoice.exponent(), regionChoice.cellX(),
                        regionChoice.cellY(), regionChoice.crop(), regionChoice.view(), regionChoice.fallback(),
                        ceiling, pixelsPerVirtualPixel, previousRegion);
                if (drawn != null && drawn.isCropped())
                    previousRegion = drawn;
                return drawn;
            }
            case OUTSIDE:
                // Nothing of it seen (culled): any level built, the fallback one asked only when none is
                return current.drawBuilt(regionChoice.fallback(), ceiling, pixelsPerVirtualPixel);
            default:
                return current.draw(level, ceiling, pixelsPerVirtualPixel);
        }
    }

    // In texture mode: a fixed size is never giant because of the zoom, a nine-slice only exists as an image
    private boolean canBeImage(CropRegion.EKind region) {
        return region == CropRegion.EKind.WHOLE || fixedTextureWidth > 0
                || (nineSlice && region == CropRegion.EKind.REGION);
    }

    // The choice of a region at the level for the view of the reference camera (or of the current view)
    private CropRegion.EKind chooseRegion(SVGGeometryCache.Entry current, int level, int pixelsPerVirtualPixel) {
        Camera camera = getReferenceCamera() != null ? getReferenceCamera() : Views.current().camera2D();
        Matrix4fc model = modelMatrix();
        ((Matrix4f) camera.getProjection().getObject()).mul((Matrix4f) camera.getView().getObject(), rootToClip);
        rootToClip.mul(model);
        innerMatrix.identity();
        innerMatrix.m00(inner.m00()).m01(inner.m01()).m10(inner.m10()).m11(inner.m11()).m30(inner.m20())
                .m31(inner.m21());
        rootToClip.mul(innerMatrix);
        current.box(pixelsPerVirtualPixel, documentBox);
        return regionChoice.choose(rootToClip, documentBox[0], documentBox[1], documentBox[2], documentBox[3],
                level);
    }

    /*
     * The rows of its own for the gradients the file animates: taken when the geometry drawn changes (one by painted
     * gradient whose gradient is animated; none when the table is full: the gradients of the file, not animated),
     * their ramps and parameters computed again from the pose of the play only when it changed
     */
    private void prepareOwnRows(SVGGeometryCache.Entry current) {
        SVGTimelineState play = animation.timelineState();
        if (play == null || !gradientsAnimated || gradientRows == null) {
            releaseOwnRows();
            return;
        }
        SVGTimeline timeline = play.timeline();
        SVGGradientRows table = cache.gradientRows();
        int count = geometry.gradientCount();
        boolean retry = ownRowsMissing && table.freedVersion() != ownRowsMissedVersion;
        if (ownRowsGeometry != geometry || retry) {
            releaseOwnRows();
            ownRowsGeometry = geometry;
            if (ownRowOf.length < count)
                ownRowOf = new int[Math.max(count, ownRowOf.length * 2)];
            int animated = 0;
            for (int g = 0; g < count; ++g)
                ownRowOf[g] = timeline.gradientSlotOf(geometry.gradientSource(g)) >= 0 ? ++animated : 0;
            ownRows = table.allocateOwn(this, animated, current.name());
            ownRowsMissing = ownRows == null && animated > 0;
            ownRowsMissedVersion = table.freedVersion();
            for (int g = 0; g < count; ++g) {
                if (ownRowOf[g] != 0)
                    ownRowOf[g] = ownRows == null ? 0 : ownRows.row(ownRowOf[g] - 1) + 1;
            }
            ownRowsWritten = false;
        }
        if (ownRows == null || (ownRowsWritten && ownRowsStamp == play.gradientStamp()))
            return;
        float[] pose = play.gradientPose();
        float[] boxes = geometry.gradientBoxes();
        for (int g = 0; g < count; ++g) {
            if (ownRowOf[g] == 0)
                continue;
            int row = ownRowOf[g] - 1;
            SVGGradient gradient = geometry.gradientSource(g);
            int at = timeline.gradientPoseStart(timeline.gradientSlotOf(gradient));
            SVGGradientMath.Ramp(gradient.stopCount(), pose, at, table.ramps(), row * SVGGradientMath.RAMP_BYTES);
            SVGGradientMath.Params(gradient, pose, at, boxes[g * 4], boxes[g * 4 + 1], boxes[g * 4 + 2],
                    boxes[g * 4 + 3], table.params(), row * SVGGradientMath.PARAM_FLOATS, gradientScratch);
            table.markDirty(row);
        }
        ownRowsStamp = play.gradientStamp();
        ownRowsWritten = true;
    }

    // Its rows of the gradient table given back (free at the next frame: drawn until the end of this one)
    private void releaseOwnRows() {
        if (ownRows != null)
            cache.gradientRows().releaseOwn(ownRows);
        ownRows = null;
        ownRowsGeometry = null;
        ownRowsMissing = false;
    }

    // The row + 1 of its own of a painted gradient of the geometry drawn, 0 when it has none
    private int ownRow(int gradient) {
        return gradient >= 0 && ownRows != null && ownRowsGeometry == geometry ? ownRowOf[gradient] : 0;
    }

    // The animations of the file at the time of this draw: their pose given to the handles (created for them)
    private void animate(SVGGeometryCache.Entry current) {
        animation.setTimeline(current.timeline());
        SVGTimelineState play = animation.timelineState();
        gradientsAnimated = play != null && play.timeline().gradientSlotCount() > 0;
        if (play == null) {
            if (states != null)
                states.setAnimation(null);
            return;
        }
        if (states == null) {
            states = new SVGElementStates();
            states.setListener(handleChanged);
        }
        states.setAnimation(play);
        animation.frame(states, current.name());
    }

    /*
     * The instance geometry of the handles brought to the geometry drawn now: built again (and its range sent again)
     * only when the geometry or what it is built from changed; given back when no element needs it
     */
    private void prepareInstance(SVGGeometryCache.Entry current) {
        instanceDrawn = false;
        // A level not on the GPU (no OpenGL) has no instance geometry; an empty level has no range, only its own
        if (states == null || states.overrides().instanceCount() == 0
                || (geometry.range() == null && !geometry.isEmpty())) {
            dropInstance();
            return;
        }
        // Drawn whole above the ceiling (a coarser level builds): its instance geometry dropped a fill there
        if (!instanceCeiling.allows(current, geometry.level())) {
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
            if (instance.fillFailure() != null)
                instanceCeiling.failed(current, geometry.level(), current.name(), instance.fillFailure());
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
            if (shared != null && sharedFirst > position)
                addPiece(shared, position, sharedFirst - position, false);
            int first = instance.run(run, SVGInstanceGeometry.RUN_FIRST_INDEX);
            int end = instance.run(run, SVGInstanceGeometry.RUN_END_INDEX);
            if (end > first && instanceRange != null)
                addPiece(instanceRange, first, end - first, true);
            position = instance.run(run, SVGInstanceGeometry.RUN_SHARED_END_INDEX);
        }
        if (shared != null && position < shared.indexCount())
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

    /*
     * The inner transformation of the document at its own size (in world units of the camera) inside the size of the
     * renderer: the image of a nine-slice is made at the size of the document, whatever the size it is drawn at
     */
    private void computeSliceInner(SVGDocument document) {
        float width = Math.abs(scale().x), height = Math.abs(scale().y);
        float pixelsPerUnit = cameraPixelsPerUnit();
        document.viewportTransform(document.width() / pixelsPerUnit, document.height() / pixelsPerUnit, viewport);
        inner.set(viewport.m00() / width, viewport.m01() / height, viewport.m10() / width, viewport.m11() / height,
                viewport.m20() / width - referencePoint.x, viewport.m21() / height - referencePoint.y);
    }

    /*
     * The parts of the image in nine-slice (slices): the viewBox stretched on the size of the renderer (size space,
     * world units), the margins at the size of the document (viewport of computeSliceInner), the texture coordinates
     * of the viewBox and of the slice lines in the image (outside its box: its transparent margin)
     */
    private void layoutSlices() {
        SVGDocument document = drawnDocument();
        float[] box = drawnImage.madeBox();
        float u0 = drawnImage.u0(), v0 = drawnImage.v0(), u1 = drawnImage.u1(), v1 = drawnImage.v1();
        float perX = (u1 - u0) / (box[2] - box[0]), perY = (v1 - v0) / (box[3] - box[1]);
        float left = document.viewBoxX(), top = document.viewBoxY();
        float right = left + document.viewBoxWidth(), bottom = top + document.viewBoxHeight();
        slices.destination(0, 0, Math.abs(scale().x), Math.abs(scale().y))
                .margins(sliceLeft * Math.abs(viewport.m00()), sliceTop * Math.abs(viewport.m11()),
                        sliceRight * Math.abs(viewport.m00()), sliceBottom * Math.abs(viewport.m11()))
                .source(u0 + (left - box[0]) * perX, v0 + (top - box[1]) * perY,
                        u0 + (right - box[0]) * perX, v0 + (bottom - box[1]) * perY)
                .sourceMargins(Math.abs(sliceLeft * perX), Math.abs(sliceTop * perY), Math.abs(sliceRight * perX),
                        Math.abs(sliceBottom * perY));
        int parts = slices.count();
        float width = Math.abs(scale().x), height = Math.abs(scale().y);
        for (int part = 0; part < NineSlice.MAX_PARTS; ++part) {
            boolean drawn = part < parts;
            float x0 = drawn ? slices.left(part) / width - referencePoint.x : 0f;
            float y0 = drawn ? slices.top(part) / height - referencePoint.y : 0f;
            float x1 = drawn ? slices.right(part) / width - referencePoint.x : 0f;
            float y1 = drawn ? slices.bottom(part) / height - referencePoint.y : 0f;
            float pu0 = drawn ? slices.uLeft(part) : 0f, pv0 = drawn ? slices.vTop(part) : 0f;
            float pu1 = drawn ? slices.uRight(part) : 0f, pv1 = drawn ? slices.vBottom(part) : 0f;
            // The corners in the order of quadCorners: (x0, y0), (x1, y0), (x1, y1), (x0, y1)
            int at = part * 8;
            Corner(sliceLocal, sliceUV, at, x0, y0, pu0, pv0);
            Corner(sliceLocal, sliceUV, at + 2, x1, y0, pu1, pv0);
            Corner(sliceLocal, sliceUV, at + 4, x1, y1, pu1, pv1);
            Corner(sliceLocal, sliceUV, at + 6, x0, y1, pu0, pv1);
        }
    }

    private static void Corner(float[] local, float[] uv, int at, float x, float y, float u, float v) {
        local[at] = x;
        local[at + 1] = y;
        uv[at] = u;
        uv[at + 1] = v;
    }

    // The indices of the nine quads of the mesh drawn alone, each as QUAD_INDICES
    private static int[] SliceIndices() {
        int[] indices = new int[NineSlice.MAX_PARTS * QUAD_INDICES.length];
        for (int part = 0; part < NineSlice.MAX_PARTS; ++part) {
            for (int i = 0; i < QUAD_INDICES.length; ++i)
                indices[part * QUAD_INDICES.length + i] = part * 4 + QUAD_INDICES[i];
        }
        return indices;
    }

    /*
     * The level of the pixels on screen per user unit of the root, along its most stretched direction, at most the
     * finest level a float holds at the extent of the document (beyond it, that level drawn larger) and the ceiling
     * of its instance geometry
     */
    private int level(SVGGeometryCache.Entry current) {
        Camera camera = getReferenceCamera() != null ? getReferenceCamera() : Views.current().camera2D();
        float worldPerPixel = ScreenPixels.WorldPerPixel(camera, worldToClip);
        Matrix4fc model = modelMatrix();
        float a = model.m00() * inner.m00() + model.m10() * inner.m01();
        float b = model.m01() * inner.m00() + model.m11() * inner.m01();
        float c = model.m00() * inner.m10() + model.m10() * inner.m11();
        float d = model.m01() * inner.m10() + model.m11() * inner.m11();
        // An element scaled up by its handle stays smooth (the scale of the handles composed last)
        float handles = states == null ? 1f : states.largestScale();
        int level = PathDetail.level(LargestScale(a, b, c, d) * handles / worldPerPixel);
        return Math.min(level, Math.min(PathDetail.maxLevel(current.extent()), instanceCeiling.of(current)));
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
        if (drawnImage != null)
            return submitQuad(batch);

        int place = batchPlace(batch);
        if (place < 0 || batch.formatOf(place) != BatchFormats.SVG)
            return false;
        if (viewCulled(batch, place))
            return true;

        SharedRange range = geometry.range();
        // Not on the GPU (an engine without OpenGL), or nothing but an instance geometry not drawn: nothing to draw
        if (range == null && !instanceDrawn)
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
     * stroke colors, its flags (drawn, fill paint replaced, stroke paint replaced) followed by the rows + 1 of its own of
     * its fill and stroke gradients (0: the row of the level). Its texel count.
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
            // The rows of its own of the animated gradients of its fill and of its stroke
            table[at + 9] = ownRows == null ? 0 : ownRow(shape.gradient(SVGGeometry.KIND_FILL));
            table[at + 10] = ownRows == null ? 0 : ownRow(shape.gradient(SVGGeometry.KIND_STROKE));
            table[at + 11] = 0;
        }
        return count * SVGGeometry.TABLE_TEXELS;
    }

    /*
     * The color of a part (0xRRGGBBAA): its paint (the color of a handle that replaces it; the color of this renderer
     * for currentColor when given; white for a gradient drawn by its row, the shader multiplies its ramp by it; else
     * its average color), its alpha multiplied by the opacities of the file and of this renderer, then by the tints
     * and opacities of the handles and by the tint of this renderer
     */
    private int color(SVGGeometry.Element shape, int element, int kind, int gradient) {
        boolean stroke = SVGGeometry.PaintsStroke(kind);
        int rgba = states != null && states.replaced(element, stroke) ? states.replacement(element, stroke)
                : gradient > 0 ? 0xFFFFFFFF
                : shape.type(kind) == ESVGPaintType.CURRENT_COLOR && currentColorSet ? currentColor
                : shape.color(kind);
        float alpha = (rgba & 0xFF) / 255f * shape.opacity(kind) * opacity
                * (states == null ? 1f : states.kindAlpha(element, stroke));
        if (states == null && !tinted)
            return (rgba & 0xFFFFFF00) | Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f);
        return Pack(((rgba >>> 24) & 0xFF) / 255f * tint.x * factor(element, 0),
                ((rgba >>> 16) & 0xFF) / 255f * tint.y * factor(element, 1),
                ((rgba >>> 8) & 0xFF) / 255f * tint.z * factor(element, 2), alpha * tint.w * factor(element, 3));
    }

    // The factor of a channel by the handles of an element
    private float factor(int element, int channel) {
        return states == null ? 1f : states.factor(element, channel);
    }

    /*
     * The box of the vertices of the file moved into the space of the model, the strokes in user units included,
     * widened by the fringes and the strokes in pixels (times how much the model and the viewBox stretch one axis more
     * than the other)
     */
    @Override
    protected boolean viewCullBounds(ViewCullBounds out) {
        if (geometry == null)
            return false;
        if (slicing) {
            // The nine parts cover the size of the renderer
            out.local(-referencePoint.x, -referencePoint.y, 1f - referencePoint.x, 1f - referencePoint.y);
            return true;
        }
        // Widened by the elements the handles moved out of it, and by its own geometry (a clip moved away, a shape
        // an animation draws); a file that draws nothing itself has the box of what its animations draw
        boolean moved = states != null && states.boxMoved();
        if (!moved && !geometry.hasBox() && !(instanceDrawn && instance.hasBox()))
            return false;
        boolean boxed = moved || geometry.hasBox();
        float boxMinX = moved ? states.boxMinX() : boxed ? geometry.minX() : Float.POSITIVE_INFINITY;
        float boxMinY = moved ? states.boxMinY() : boxed ? geometry.minY() : Float.POSITIVE_INFINITY;
        float boxMaxX = moved ? states.boxMaxX() : boxed ? geometry.maxX() : Float.NEGATIVE_INFINITY;
        float boxMaxY = moved ? states.boxMaxY() : boxed ? geometry.maxY() : Float.NEGATIVE_INFINITY;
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
        if (drawnImage != null) {
            drawQuadAlone();
            return;
        }
        SharedRange range = geometry.range();
        if (range == null && !instanceDrawn)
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
     * Frees its material, the range of its own geometry (a trim, a dash offset, a clip moved) and the image of its own
     * in texture mode; the geometries and the shared images stay in the caches of the engine.
     */
    @Override
    public void unload() {
        gradientTableBound = false;
        dropInstance();
        previousRegion = null;
        releaseOwnRows();
        useMaterialOf(null);
        releaseImages();
        drawnImage = null;
        if (quadMesh != null) {
            quadMesh.release();
            quadMesh = null;
        }
        if (sliceMesh != null) {
            sliceMesh.release();
            sliceMesh = null;
        }
        super.unload();
    }

    // ---- Texture mode ----

    /*
     * Draws with the material of the page of the image, or with its own material for null; material() stays its own
     * (the material of the game kept, the page shared by other renderers not changed through it)
     */
    private void useMaterialOf(SVGTextureImage image) {
        Material wanted = image == null ? null : image.material();
        if (pageMaterial == wanted)
            return;
        pageMaterial = wanted;
        RendererAccess.renderer().setDrawMaterial(this, wanted);
    }

    private boolean colorsLinear() {
        return Views.current().engine().colors().resolve(material().getColorSpace(),
                Views.current().colorSpace()).isLinear();
    }

    /*
     * The image to draw now (drawnImage), true when made: its size from the size of the file on screen (by steps) or
     * the fixed one, shared while the handles are as the file has them or while no animation of the file plays (the
     * key then holds the values of the handles: renderers whose handles hold the same values share it), else its own;
     * asked when not made (drawn in vector meanwhile, or in the image of its own asked when a handle changed)
     */
    private boolean chooseImage(SVGGeometryCache.Entry current) {
        if (!textures.hasBackend() || !geometry.hasBox())
            return false;
        if (steps == null) {
            steps = new SVGTextureSteps(textures.maxTextureSize());
            if (fixedTextureWidth > 0)
                steps.setFixedSize(fixedTextureWidth, fixedTextureHeight);
        }
        boolean moved = states != null && states.boxMoved();
        float minX = moved ? states.boxMinX() : geometry.minX();
        float minY = moved ? states.boxMinY() : geometry.minY();
        float maxX = moved ? states.boxMaxX() : geometry.maxX();
        float maxY = moved ? states.boxMaxY() : geometry.maxY();
        if (!(maxX - minX > 0f && maxY - minY > 0f))
            return false;
        // The axes of the box on screen (columns of model x inner, rotation included), its margins in pixels
        Camera camera = getReferenceCamera() != null ? getReferenceCamera() : Views.current().camera2D();
        float worldPerPixel = ScreenPixels.WorldPerPixel(camera, worldToClip);
        Matrix4fc model = modelMatrix();
        float a = model.m00() * inner.m00() + model.m10() * inner.m01();
        float b = model.m01() * inner.m00() + model.m11() * inner.m01();
        float c = model.m00() * inner.m10() + model.m10() * inner.m11();
        float d = model.m01() * inner.m10() + model.m11() * inner.m11();
        float margin = SVGImageAim.Margin(geometry.pixelMargin());
        steps.update((maxX - minX) * (float) Math.hypot(a, b) / worldPerPixel + 2f * margin,
                (maxY - minY) * (float) Math.hypot(c, d) / worldPerPixel + 2f * margin);
        int width = steps.width(), height = steps.height();
        if (width < 1 || height < 1)
            return false;
        // Too large for an image: sharp in vector rather than stretched (a nine-slice only exists as an image)
        if (steps.isBounded() && !nineSlice) {
            imageable = false;
            letImagesGo();
            return false;
        }

        SVGData drawn = current.data();
        boolean linear = colorsLinear();
        // An image of a fixed size is stretched with the draw, its strokes too: the same on every surface
        int pixelScale = fixedTextureWidth > 0 ? 1 : current.pixelScale(ScreenPixels.PerVirtualPixel());
        if (states == null || states.atFileState()) {
            releaseOwnImage();
            sharedKey.set(drawn, current.document(), width, height, currentColor, currentColorSet, antialiasing,
                    linear).pixelScale(pixelScale);
            SVGTextureImage image = textures.shared(sharedKey);
            holdShared(image);
            if (!image.isReady()) {
                // A first guess: aimed again from the geometry the image is made from
                aim.set(width, height, minX, minY, maxX, maxY, geometry.pixelMargin(), 1f);
                aim.to(image, 0);
                textures.request(image, null);
                return false;
            }
            drawnImage = image;
            return true;
        }
        if (states.shareableByValue()) {
            sharedKey.set(drawn, current.document(), width, height, currentColor, currentColorSet, antialiasing,
                    linear).pixelScale(pixelScale).handles(states.values());
            SVGTextureImage image = textures.shared(sharedKey);
            holdShared(image);
            if (image.isReady()) {
                releaseOwnImage();
                drawnImage = image;
                return true;
            }
            // Made from the handles of this renderer (OwnSource checks they still hold the values of the key); while
            // its own image of these values is still asked, only that one: both would be made by the same rendering
            if (ownImage == null || ownImage.isDropped()) {
                textures.request(image, ownSource());
                return false;
            }
            ownKey.set(drawn, current.document(), width, height, currentColor, currentColorSet, antialiasing, linear)
                    .pixelScale(pixelScale);
            textures.drawn(ownImage);
            if (!ownImage.isMade(states.handlesVersion()))
                return false;
            textures.request(image, ownSource());
            drawnImage = ownImage;
            return true;
        }
        ownKey.set(drawn, current.document(), width, height, currentColor, currentColorSet, antialiasing, linear)
                .pixelScale(pixelScale);
        holdShared(null);
        if (ownImage == null || ownImage.isDropped())
            ownImage = textures.newOwn(ownKey);
        textures.drawn(ownImage);
        if (!ownImage.isMade(states.handlesVersion())) {
            textures.request(ownImage, ownSource());
            return false;
        }
        drawnImage = ownImage;
        return true;
    }

    private OwnSource ownSource() {
        if (ownSource == null)
            ownSource = new OwnSource();
        return ownSource;
    }

    private void releaseOwnImage() {
        if (ownImage != null) {
            textures.releaseOwn(ownImage);
            ownImage = null;
        }
    }

    // Too large on screen for an image: those of a smaller size let go
    private void letImagesGo() {
        releaseOwnImage();
        holdShared(null);
    }

    // Holds this shared image (null: none), the one held before let go (dropped with its last renderer)
    private void holdShared(SVGTextureImage image) {
        if (image == sharedImage)
            return;
        if (sharedImage != null)
            textures.release(sharedImage);
        sharedImage = image;
        if (image != null)
            textures.retain(image);
    }

    // Elements of the last composition of the handles drawn by an instance geometry (trim, dash offset, moved clip)
    private boolean hasInstanceElements() {
        return states != null && states.overrides().instanceCount() > 0;
    }

    // No image held: back in vector, another file, unloaded (nothing of the file kept)
    private void releaseImages() {
        releaseOwnImage();
        holdShared(null);
        sharedKey.clear();
        lastGeometry = null;
    }

    /*
     * A handle changed (during the update, or anywhere on the main thread): in texture mode, the image of its own is
     * asked for the next rendering, at the size of the last draw (drawn in texture from that frame on)
     */
    private void onHandleChanged() {
        // A trim or dashes: drawn in vector (display); a clip moved is only known at the composition, its first image
        // asked for nothing
        if (drawMode != ESVGDrawMode.TEXTURE || !imageable || steps == null || steps.width() < 1 || states.atFileState()
                || hasInstanceElements() || states.setsTrimOrDashes() || gradientsAnimated)
            return;
        // The values of the handles already have their shared image: drawn by the next display
        if (states.shareableByValue() && sharedKey.data() != null) {
            SVGTextureImage existing = textures.findShared(sharedKey.handles(states.values()));
            if (existing != null && existing.isReady())
                return;
        }
        if (ownImage == null || ownImage.isDropped()) {
            // The key of the last draw, shared (an image of its own is made at its first draw otherwise)
            if (sharedKey.data() == null)
                return;
            ownKey.set(sharedKey.data(), sharedKey.document(), sharedKey.width(), sharedKey.height(),
                    sharedKey.currentColor(), sharedKey.currentColorSet(), sharedKey.antialiasing(),
                    sharedKey.linear()).pixelScale(sharedKey.pixelScale());
            ownImage = textures.newOwn(ownKey);
        }
        textures.request(ownImage, ownSource());
    }

    // The tint of the quad: the tint of this renderer and its opacity, premultiplied, in the color space of the draw
    private void updateQuadTint() {
        boolean linear = colorsLinear();
        if (quadTintCurrent && quadTintLinear == linear)
            return;
        quadTintCurrent = true;
        quadTintLinear = linear;
        float alpha = opacity * tint.w;
        quadTint.setR(SVGColors.Premultiplied(tint.x, alpha, linear));
        quadTint.setG(SVGColors.Premultiplied(tint.y, alpha, linear));
        quadTint.setB(SVGColors.Premultiplied(tint.z, alpha, linear));
        quadTint.setA(alpha);
        setTintColor(quadTint);
    }

    // The corners of the box of the image in the space of the model (inner), with their texture coordinates
    private void quadCorners() {
        float[] box = drawnImage.madeBox();
        for (int corner = 0; corner < 4; ++corner) {
            // 0: minimum x and y, 1: maximum x, 2: both maximum, 3: maximum y
            float x = corner == 1 || corner == 2 ? box[2] : box[0];
            float y = corner >= 2 ? box[3] : box[1];
            quadLocal[corner * 2] = inner.m00() * x + inner.m10() * y + inner.m20();
            quadLocal[corner * 2 + 1] = inner.m01() * x + inner.m11() * y + inner.m21();
            quadUV[corner * 2] = corner == 1 || corner == 2 ? drawnImage.u1() : drawnImage.u0();
            quadUV[corner * 2 + 1] = corner >= 2 ? drawnImage.v1() : drawnImage.v0();
        }
    }

    // The quad of the image in the batch (BatchFormats.SPRITE, the material of its page), culled like the vector draw
    private boolean submitQuad(DrawBatch2D batch) {
        int place = batchPlace(batch);
        if (place < 0 || batch.formatOf(place) != BatchFormats.SPRITE)
            return false;
        if (viewCulled(batch, place))
            return true;
        updateQuadTint();
        if (slicing)
            return submitSlices(batch, place);
        quadCorners();
        Matrix4fc model = modelMatrix();
        float[] world = quadLocal;
        float x0 = WorldX(model, world, 0), y0 = WorldY(model, world, 0);
        float x1 = WorldX(model, world, 1), y1 = WorldY(model, world, 1);
        float x2 = WorldX(model, world, 2), y2 = WorldY(model, world, 2);
        float x3 = WorldX(model, world, 3), y3 = WorldY(model, world, 3);
        batch.quad(batchState(place), getLayer(), getSortDepth(),
                x0, y0, quadUV[0], quadUV[1], x1, y1, quadUV[2], quadUV[3],
                x2, y2, quadUV[4], quadUV[5], x3, y3, quadUV[6], quadUV[7],
                batchColor(), drawnImage.u0(), drawnImage.u1(), drawnImage.v0(), drawnImage.v1());
        textures.drawn(drawnImage);
        return true;
    }

    // The parts of the nine-slice in one draw of the batch (BatchFormats.SPRITE), read only inside the image
    private boolean submitSlices(DrawBatch2D batch, int place) {
        layoutSlices();
        Matrix4fc model = modelMatrix();
        int color = batchColor();
        int parts = slices.count();
        batch.beginDraw(batchState(place), getLayer(), getSortDepth());
        batch.textureRegion(Math.min(drawnImage.u0(), drawnImage.u1()), Math.max(drawnImage.u0(), drawnImage.u1()),
                Math.min(drawnImage.v0(), drawnImage.v1()), Math.max(drawnImage.v0(), drawnImage.v1()));
        for (int corner = 0; corner < parts * 4; ++corner) {
            batch.vertex(WorldX(model, sliceLocal, corner), WorldY(model, sliceLocal, corner), sliceUV[corner * 2],
                    sliceUV[corner * 2 + 1], color);
        }
        for (int i = 0; i < parts * QUAD_INDICES.length; ++i)
            batch.index(SLICE_INDICES[i]);
        batch.endDraw();
        textures.drawn(drawnImage);
        return true;
    }

    private static float WorldX(Matrix4fc model, float[] local, int corner) {
        return model.m00() * local[corner * 2] + model.m10() * local[corner * 2 + 1] + model.m30();
    }

    private static float WorldY(Matrix4fc model, float[] local, int corner) {
        return model.m01() * local[corner * 2] + model.m11() * local[corner * 2 + 1] + model.m31();
    }

    // The quad drawn alone by its mesh (texture2D, the material of the page, the model of this renderer)
    private void drawQuadAlone() {
        updateQuadTint();
        if (slicing) {
            drawSlicesAlone();
            return;
        }
        quadCorners();
        for (int corner = 0; corner < 4; ++corner) {
            quadRegion[corner * 4] = drawnImage.u0();
            quadRegion[corner * 4 + 1] = drawnImage.u1();
            quadRegion[corner * 4 + 2] = drawnImage.v0();
            quadRegion[corner * 4 + 3] = drawnImage.v1();
        }
        if (quadMesh == null) {
            quadMesh = new Mesh(true);
            quadPositions = quadMesh.addVboFloat(quadLocal, 2, Mesh.DYNAMIC_STORE);
            quadTexCoords = quadMesh.addVboFloat(quadUV, 2, Mesh.DYNAMIC_STORE);
            quadRegions = quadMesh.addVboFloat(Mesh.COMMON_TEXTURE_REGION_CHANNEL, quadRegion, 4, Mesh.DYNAMIC_STORE);
            quadMesh.setEbo(QUAD_INDICES);
            quadMesh.retain();
        } else {
            quadMesh.updateVbo(quadLocal, quadPositions);
            quadMesh.updateVbo(quadUV, quadTexCoords);
            quadMesh.updateVbo(quadRegion, quadRegions);
        }
        quadMesh.draw();
        textures.drawn(drawnImage);
    }

    // The nine parts drawn alone by their mesh (texture2D, the material of the page, the model of this renderer)
    private void drawSlicesAlone() {
        layoutSlices();
        float u0 = Math.min(drawnImage.u0(), drawnImage.u1()), u1 = Math.max(drawnImage.u0(), drawnImage.u1());
        float v0 = Math.min(drawnImage.v0(), drawnImage.v1()), v1 = Math.max(drawnImage.v0(), drawnImage.v1());
        for (int corner = 0; corner < NineSlice.MAX_PARTS * 4; ++corner) {
            sliceRegion[corner * 4] = u0;
            sliceRegion[corner * 4 + 1] = u1;
            sliceRegion[corner * 4 + 2] = v0;
            sliceRegion[corner * 4 + 3] = v1;
        }
        if (sliceMesh == null) {
            sliceMesh = new Mesh(true);
            slicePositions = sliceMesh.addVboFloat(sliceLocal, 2, Mesh.DYNAMIC_STORE);
            sliceTexCoords = sliceMesh.addVboFloat(sliceUV, 2, Mesh.DYNAMIC_STORE);
            sliceRegions = sliceMesh.addVboFloat(Mesh.COMMON_TEXTURE_REGION_CHANNEL, sliceRegion, 4,
                    Mesh.DYNAMIC_STORE);
            sliceMesh.setEbo(SLICE_INDICES);
            sliceMesh.retain();
        } else {
            sliceMesh.updateVbo(sliceLocal, slicePositions);
            sliceMesh.updateVbo(sliceUV, sliceTexCoords);
            sliceMesh.updateVbo(sliceRegion, sliceRegions);
        }
        sliceMesh.draw();
        textures.drawn(drawnImage);
    }

    /*
     * The source of the image of its own: its file at the level of the image size, its elements as its handles make
     * them (composed at the start of the rendering, so that a handle changed during the update is drawn from its frame)
     */
    private final class OwnSource implements ISVGImageSource, SVGImageTable.IOverrides, SVGImageAim.ILevels {
        private final SVGImageTable imageTable = new SVGImageTable();
        private SVGGeometry rasterGeometry;
        private int[] rasterRows;
        private SVGTextureImage.Key key;
        private SVGGeometryCache.Entry entry;

        @Override
        public boolean prepare(SVGTextureImage image) {
            SVGGeometryCache.Entry current = currentEntry();
            key = image.key();
            if (current == null || states == null || lastGeometry == null || current.document() != key.document())
                return false;
            // Zoomed deep since the image was asked: only a part of the file
            if (lastGeometry.isCropped())
                return false;
            // A shared image of handles: only while this renderer still holds their values (another one asks it too)
            if (!image.isOwn() && (!states.shareableByValue() || !states.values().equals(key.handlesValues())))
                return false;
            SVGGeometry base = lastGeometry;
            entry = current;
            // The first guess, from the geometry drawn; then from the one the image is made from: its box is not the same
            if (!aimFrom(base, aim) || !(image.isOwn() ? aim.aimAt(aim.level(), this)
                    : aim.settle(aim.level(), this))) {
                finished();
                return false;
            }
            current.draw(aim.level(), PathDetail.MAX_LEVEL, key.pixelScale());
            rasterRows = current.gradientRows(rasterGeometry);
            // A shared image is of the values of its key (version 0), an image of its own of the handles now
            aim.to(image, image.isOwn() ? states.handlesVersion() : 0);
            return true;
        }

        // The elements as the handles make them on the geometry, and their box; false when nothing is drawn
        private boolean aimFrom(SVGGeometry geometry, SVGImageAim aim) {
            states.update(geometry, entry);
            if (!geometry.hasBox())
                return false;
            boolean moved = states.boxMoved();
            aim.set(key.width(), key.height(), moved ? states.boxMinX() : geometry.minX(),
                    moved ? states.boxMinY() : geometry.minY(), moved ? states.boxMaxX() : geometry.maxX(),
                    moved ? states.boxMaxY() : geometry.maxY(), geometry.pixelMargin(), states.largestScale());
            return true;
        }

        @Override
        public boolean aim(int level, SVGImageAim aim) {
            rasterGeometry = entry.built(level, key.pixelScale());
            if (rasterGeometry == null || rasterGeometry.range() == null) {
                entry.prepare(level, key.pixelScale());
                return false;
            }
            return aimFrom(rasterGeometry, aim);
        }

        @Override
        public SVGGeometry geometry() {
            return rasterGeometry;
        }

        @Override
        public int[] gradientRows() {
            return rasterRows;
        }

        @Override
        public int writeTable(int first, int end) {
            return imageTable.write(rasterGeometry, rasterRows, this, key.currentColor(), key.currentColorSet(),
                    first, end);
        }

        @Override
        public int[] table() {
            return imageTable.table();
        }

        @Override
        public int extraLayerCount() {
            return states.handleLayerCount();
        }

        @Override
        public int extraLayerFirst(int layer) {
            return states.handleLayerFirst(layer);
        }

        @Override
        public int extraLayerEnd(int layer) {
            return states.handleLayerEnd(layer);
        }

        @Override
        public float extraLayerOpacity(int layer) {
            return states.handleLayerOpacity(layer);
        }

        @Override
        public void finished() {
            rasterGeometry = null;
            rasterRows = null;
            key = null;
            entry = null;
        }

        @Override
        public float[] matrices() {
            return states.matrices();
        }

        @Override
        public boolean drawn(int element) {
            return states.drawn(element);
        }

        @Override
        public boolean replaced(int element, boolean stroke) {
            return states.replaced(element, stroke);
        }

        @Override
        public int replacement(int element, boolean stroke) {
            return states.replacement(element, stroke);
        }

        @Override
        public float factor(int element, int channel) {
            return states.factor(element, channel);
        }

        @Override
        public float alphaInLayer(int element) {
            return states.alphaInLayer(element);
        }

        @Override
        public float kindAlpha(int element, boolean stroke) {
            return states.kindAlpha(element, stroke);
        }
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
