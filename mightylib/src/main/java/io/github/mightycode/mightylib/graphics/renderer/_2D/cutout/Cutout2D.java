package io.github.mightycode.mightylib.graphics.renderer._2D.cutout;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.GLStateCache;
import io.github.mightycode.mightylib.graphics.internal.SavedViewport;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.EFrameBufferFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.Batches2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal.CutoutAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal.CutoutModes;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal.CutoutRuns;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal.IViewCutout;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer.internal.PixelScaleValue;
import io.github.mightycode.mightylib.graphics.shader.Shader;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.graphics.surface.BasicBindableObject;
import io.github.mightycode.mightylib.graphics.surface.TextureParameters;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.internal.ViewBox;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.List;
import java.util.Objects;

import static org.lwjgl.opengl.GL11.GL_RED;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.glTexParameteri;
import static org.lwjgl.opengl.GL33.GL_TEXTURE_SWIZZLE_A;
import static org.lwjgl.opengl.GL33.GL_TEXTURE_SWIZZLE_B;
import static org.lwjgl.opengl.GL33.GL_TEXTURE_SWIZZLE_G;
import static org.lwjgl.opengl.GL30.GL_COLOR;
import static org.lwjgl.opengl.GL30.glClearBufferfv;

/**
 * The cutout image of a scene (Scene.enableCutout2D): one channel at the size of the surface of the view, 1 in the
 * enabled zones of its set, drawn once per frame when the scene starts drawing its surface, through the camera of the
 * view (the same pixels as the tiles at any zoom). A draw whose material reads it
 * ({@code Material.setCutout}) is seen only outside the zones or only inside them; nothing else is cut, a draw into
 * another target never. An edge of a few pixels ({@link #setEdge}) dithers the inner border of the zones, in the
 * drawing only. Deleted with its view; main thread.
 */
public final class Cutout2D {
    /** The texture unit of the image, refused to the materials. */
    public static final int IMAGE_UNIT = CutoutModes.IMAGE_UNIT;

    private static final float[] CLEAR = {0f, 0f, 0f, 0f};
    private static final int WHITE = 0xFFFFFFFF;
    // The debug view: translucent cyan (RGBA)
    private static final int OVERLAY = 0x00FFFF80;

    static {
        CutoutAccess.setCutout(new Access());
    }

    private final IView view;
    // The surface of the view: draws into another target are never cut
    private final FrameBuffer surface;
    // Made again when the surface changes size
    private FrameBuffer image;
    private final CutoutRuns runs = new CutoutRuns();
    private final ViewCutout viewCutout = new ViewCutout();
    private final ShaderValue imageUnitValue = new ShaderValue(ShaderUniforms.CUTOUT_IMAGE, Integer.class,
            IMAGE_UNIT);
    private final int[] bounds = new int[4];
    private final ViewBox viewBox = new ViewBox();
    private final SavedViewport viewport = new SavedViewport();
    private final CutoutRuns.IRectSink sink = this::pixelRect;

    private CutoutSet2D set;
    private Camera2D camera;
    private int edge;
    private boolean enabled = true;
    private boolean released;
    private Material material;
    // The debug view over the surface (setShowImage), made at its first use
    private Material overlay;
    private boolean showImage;
    private long drawnFrame = -1;

    private int lastZones;
    private int lastRects;

    // During a drawing
    private DrawBatch2D batch;
    private int state;
    private float pixelsPerUnit;

    private Cutout2D(IView view, FrameBuffer surface) {
        this.view = Objects.requireNonNull(view, "view");
        this.surface = Objects.requireNonNull(surface, "surface");
        camera = view.camera2D();
        createImage();
    }

    private void createImage() {
        image = new FrameBuffer(new BasicBindableObject().setQualityTexture(TextureParameters.PIXEL_ART_PARAMETERS),
                surface.getWidth(), surface.getHeight(), EFrameBufferFormat.R8, false);
        // Read as its red everywhere: the debug view is a tint where the image is 1 (the red read by the shaders is
        // not changed)
        GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);
        GLContext.currentState().bindTexture(GL_TEXTURE_2D, image.getRenderTextureId());
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_SWIZZLE_G, GL_RED);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_SWIZZLE_B, GL_RED);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_SWIZZLE_A, GL_RED);
        Logger.CheckOpenGLError("Swizzle of the cutout image : " + image.getRenderTextureId());
    }

    private boolean hasSurfaceSize() {
        return image.getWidth() == surface.getWidth() && image.getHeight() == surface.getHeight();
    }

    private void followSurface() {
        if (hasSurfaceSize())
            return;

        // The draws asked before may read it
        GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);
        image.unload();
        createImage();
        if (overlay != null)
            overlay.setMainTexture(image);
    }

    /** The zones drawn, {@code null} (the default) for none: the image is empty. */
    public CutoutSet2D set() {
        return set;
    }

    public Cutout2D setSet(CutoutSet2D set) {
        checkAlive();
        this.set = set;
        return this;
    }

    /** The camera the zones are drawn through: {@code camera2D()} of the scene by default. */
    public Camera2D camera() {
        return camera;
    }

    public Cutout2D setCamera(Camera2D camera) {
        checkAlive();
        this.camera = Objects.requireNonNull(camera, "camera");
        return this;
    }

    /** Width of the dithered inner border of the zones, in pixels of the set (0, the default: a sharp border). */
    public int edge() {
        return edge;
    }

    /**
     * Sets the width of the dithered inner border of the zones, in pixels of the set: drawn only (the collisions and
     * the shadows cut the whole zone), denser toward the inside, anchored to the pixels of the world.
     * @throws IllegalArgumentException below 0
     */
    public Cutout2D setEdge(int pixels) {
        if (pixels < 0)
            throw new IllegalArgumentException("The edge is 0 pixels or more, got " + pixels);
        edge = pixels;
        return this;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Disabled, the image stays empty: a draw kept outside the zones is seen everywhere, a draw kept inside nowhere.
     */
    public Cutout2D setEnabled(boolean enabled) {
        this.enabled = enabled;
        return this;
    }

    public boolean isShowImage() {
        return showImage;
    }

    /** A debug view: the image drawn in translucent cyan over the surface of the view, HUD included (not saved). */
    public Cutout2D setShowImage(boolean showImage) {
        this.showImage = showImage;
        return this;
    }

    /**
     * The image: one channel (R8), 1 in the zones, at the size of the surface of the view. Another object once that size
     * changed (a window resized, with a surface as fine as it): call this again at each use.
     */
    public IRenderTextureBindable getImage() {
        return image;
    }

    /** Zones drawn at the last drawing (enabled, meeting the view). */
    public int lastZones() {
        return lastZones;
    }

    /** Rectangles drawn at the last drawing. */
    public int lastRects() {
        return lastRects;
    }

    /**
     * Draws the image again, now: for a view that moves its camera or the zones after it started drawing its surface
     * (the image is otherwise drawn once per frame, before the world). The target bound, the viewport and the
     * scissor are given back.
     * @throws IllegalStateException once released with its view
     */
    public void render() {
        checkAlive();
        drawnFrame = Batches2D.of(view.engine()).frame();
        followSurface();
        GLStateCache glState = GLContext.currentState();
        viewport.save();
        boolean scissor = glState.isEnabled(GLStateCache.SCISSOR_TEST);

        // The draws asked before go to their target
        image.bindFrameBuffer();
        if (scissor)
            glState.capability(GLStateCache.SCISSOR_TEST, false);
        GLContext.setViewport(0, 0, image.getWidth(), image.getHeight(), surfaceScale());
        glClearBufferfv(GL_COLOR, 0, CLEAR);

        lastZones = 0;
        lastRects = 0;
        if (enabled && set != null && !set.zones().isEmpty())
            drawZones();

        // The zones sent into the image
        image.unbindFrameBuffer();
        if (scissor)
            glState.capability(GLStateCache.SCISSOR_TEST, true);
        viewport.giveBack();
    }

    // Pixels of the surface, and of the image, per virtual pixel
    private int surfaceScale() {
        return PixelScaleValue.OfSurface(surface.getWidth(),
                view.context().getWindow().getInfo().getVirtualSizeRef().x);
    }

    private void drawZones() {
        if (material == null) {
            material = new Material(EngineResources.COLOR_SHAPE_2D);
            material.setBlendMode(EBlendMode.NONE);
            material.retain();
        }
        batch = view.batch2D();
        // Its program still loading: the zones are drawn once it is loaded
        state = batch.state(material, camera, ELightReception2D.NONE);
        if (state < 0) {
            batch = null;
            return;
        }

        pixelsPerUnit = set.pixelsPerUnit();
        // The view in pixels of the set, a pixel more on each side
        viewBox.viewOf(camera);
        int left = Clamp(Math.floor(viewBox.minX() * pixelsPerUnit) - 1);
        int top = Clamp(Math.floor(viewBox.minY() * pixelsPerUnit) - 1);
        int right = Clamp(Math.ceil(viewBox.maxX() * pixelsPerUnit) + 1);
        int bottom = Clamp(Math.ceil(viewBox.maxY() * pixelsPerUnit) + 1);

        List<CutoutZone2D> zones = set.zones();
        for (int i = 0; i < zones.size(); ++i) {
            CutoutZone2D zone = zones.get(i);
            if (!zone.isEnabled())
                continue;
            zone.bounds(bounds);
            if (bounds[0] >= right || (long) bounds[0] + bounds[2] <= left || bounds[1] >= bottom
                    || (long) bounds[1] + bounds[3] <= top)
                continue;
            ++lastZones;
            lastRects += runs.emit(zone, left, top, right - left, bottom - top, edge, sink);
        }
        batch = null;
    }

    private static int Clamp(double pixel) {
        return (int) Math.max(Integer.MIN_VALUE / 2, Math.min(Integer.MAX_VALUE / 2, pixel));
    }

    // A rectangle of pixels of the set, in world units
    private void pixelRect(int left, int top, int width, int height) {
        float minX = left / pixelsPerUnit;
        float minY = top / pixelsPerUnit;
        float maxX = (left + width) / pixelsPerUnit;
        float maxY = (top + height) / pixelsPerUnit;
        batch.quad(state, 0, 0f,
                minX, minY, 0f, 0f,
                maxX, minY, 1f, 0f,
                maxX, maxY, 1f, 1f,
                minX, maxY, 0f, 1f,
                WHITE);
    }

    private void checkAlive() {
        if (released)
            throw new IllegalStateException("The cutout image of " + view.getClass().getSimpleName()
                    + " was released with its view");
    }

    // ---- Engine ----

    private void frameStarted() {
        if (released)
            return;
        // Drawn by the view before its surface followed the window: drawn again at the new size
        if (Batches2D.of(view.engine()).frame() != drawnFrame || !hasSurfaceSize())
            render();
    }

    // The image drawn over the whole surface bound, through the screen camera of the view
    private void surfaceEnding() {
        if (released || !showImage || !surface.isBound())
            return;
        if (overlay == null) {
            overlay = new Material(EngineResources.TEXTURE_2D);
            overlay.setMainTexture(image);
            overlay.setBlendMode(EBlendMode.ALPHA);
            overlay.retain();
        }
        DrawBatch2D viewBatch = view.batch2D();
        Camera2D screen = view.screenCamera2D();
        int overlayState = viewBatch.state(overlay, screen, ELightReception2D.NONE);
        if (overlayState < 0)
            return;

        // Over every draw of a sorted view, whatever its layer: a barrier
        if (viewBatch.getDrawSortKey() != null)
            viewBatch.flush();
        float right = screen.getViewWidth();
        float bottom = screen.getViewHeight();
        // Its top row at the top of the view: the rows of the texture go up
        viewBatch.quad(overlayState, 0, 0f,
                0f, 0f, 0f, 1f,
                right, 0f, 1f, 1f,
                right, bottom, 1f, 0f,
                0f, bottom, 0f, 0f,
                OVERLAY);
    }

    private void release() {
        if (released)
            return;
        released = true;
        set = null;
        if (material != null) {
            material.release();
            material = null;
        }
        if (overlay != null) {
            overlay.release();
            overlay = null;
        }
        image.unload();
    }

    private final class ViewCutout implements IViewCutout {
        @Override
        public boolean isReadable() {
            return !released && surface.isBound();
        }

        @Override
        public void send(Shader program) {
            image.bindRenderTexture(IMAGE_UNIT);
            int location = program.location(imageUnitValue.getName());
            if (location != -1)
                program.sendValue(location, imageUnitValue);
        }
    }

    private static final class Access implements CutoutAccess.ICutoutAccess {
        @Override
        public Cutout2D create(IView view, FrameBuffer surface) {
            return new Cutout2D(view, surface);
        }

        @Override
        public IViewCutout viewCutout(Cutout2D cutout) {
            return cutout.viewCutout;
        }

        @Override
        public void frameStarted(Cutout2D cutout) {
            cutout.frameStarted();
        }

        @Override
        public void surfaceEnding(Cutout2D cutout) {
            cutout.surfaceEnding();
        }

        @Override
        public void release(Cutout2D cutout) {
            cutout.release();
        }
    }
}
