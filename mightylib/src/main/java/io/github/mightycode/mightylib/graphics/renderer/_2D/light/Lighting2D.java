package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.EFrameBufferFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.Batches2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.internal.IViewLight;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.internal.LightAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.internal.LightModes;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer.internal.PixelScaleValue;
import io.github.mightycode.mightylib.graphics.shader.Shader;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.graphics.surface.BasicBindableObject;
import io.github.mightycode.mightylib.graphics.surface.TextureParameters;
import io.github.mightycode.mightylib.graphics.utils.GpuTimer;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector2fc;
import org.joml.Vector2i;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.lwjgl.opengl.GL30.GL_COLOR;
import static org.lwjgl.opengl.GL30.glClearBufferfv;

/**
 * The 2D lighting of a view (Scene.enableLighting2D): its lights are drawn added into its light image, cleared to the
 * ambient light (another one in its zones, addAmbientZone), at the virtual size of the view, once per frame before the
 * world (when the view starts drawing its surface). Under a surface as fine as the window (ESurfaceResolution.WINDOW),
 * the light and its shadows keep the pixels of the game, stuck to the world while the view moves by pixels of the
 * window. The 2D shaders read the image at the pixel of each fragment and multiply its color by it: a draw with the
 * camera of the lighting is lit, a HUD on the screen camera is not (Renderer.setLightReception). The image is linear,
 * in 16-bit floats: lights add up above 1, colors are given in sRGB. Its GL objects are deleted with the view.
 * Main thread.
 */
public final class Lighting2D {
    /** The texture unit of the light image while a lit draw is drawn: refused to the materials. */
    public static final int IMAGE_UNIT = LightModes.IMAGE_UNIT;
    /** The format of the light image: linear values in 16-bit floats, above 1 kept. */
    public static final EFrameBufferFormat IMAGE_FORMAT = EFrameBufferFormat.RGBA16F;
    /**
     * The texture unit of the occlusion image in the materials of the lights of the engine (named by the uniform
     * mlOcclusion of utils/shadow2D.glsl).
     */
    public static final int OCCLUSION_UNIT = 1;
    /** The largest side of the occlusion image by default, in pixels (setOcclusionLimit). */
    public static final int DEFAULT_OCCLUSION_LIMIT = 4096;

    static {
        LightAccess.setLighting(new Access());
    }

    private final IView view;
    // The surface of the view: draws into another target are never lit
    private final FrameBuffer surface;
    // At the virtual size of the view, a margin more under a finer surface (grid): made again when that size changes
    private FrameBuffer image;
    // Where its pixels are under the surface, at its last drawing
    private final LightGrid grid = new LightGrid();
    // Draws it under a finer surface; the camera of the lighting otherwise
    private final LightImageCamera gridCamera = new LightImageCamera();

    private final Color4f ambient = new Color4f(1f, 1f, 1f, 1f);
    // The ambient light decoded to linear: the clear value of the image, and the light of an AMBIENT draw
    private final float[] ambientClear = {1f, 1f, 1f, 1f};
    private final Vector3f ambientLinear = new Vector3f(1f, 1f, 1f);
    private final ShaderValue ambientValue = new ShaderValue(ShaderUniforms.LIGHT_AMBIENT, Vector3f.class,
            ambientLinear);
    private final ShaderValue imageUnitValue = new ShaderValue(ShaderUniforms.LIGHT_IMAGE, Integer.class, IMAGE_UNIT);
    private final ShaderValue ditherValue = new ShaderValue(ShaderUniforms.LIGHT_DITHER, Integer.class, 0);
    // Those of the image read now, by the draws asked since it was drawn
    private int readScale = 1;
    private final Vector2i readOffset = new Vector2i();
    private final ShaderValue surfaceScaleValue = new ShaderValue(ShaderUniforms.SURFACE_SCALE, Integer.class, 1);
    private final ShaderValue readOffsetValue = new ShaderValue(ShaderUniforms.LIGHT_OFFSET, Vector2i.class,
            readOffset);

    private Camera2D camera;
    private final LightList lights = new LightList(this);
    private final List<ILightImageDrawer> drawers = new ArrayList<>();
    // What stops the light of the lights with shadows
    private final List<IOccluderGrid2D> occluderGrids = new ArrayList<>();
    private final List<IOccluderGrid2D> occluderGridsView = Collections.unmodifiableList(occluderGrids);
    private final OccluderList occluders = new OccluderList(this);
    private final List<IOcclusionDrawer> occlusionDrawers = new ArrayList<>();
    // Where the ambient light is another one
    private final AmbientLightZoneList ambientZones = new AmbientLightZoneList(this);
    private final AmbientLightDrawing ambientDrawing = new AmbientLightDrawing(ambientZones);
    // The AMBIENT draws read the image of the ambient light: a zone was visible at the last drawing of the light image
    private boolean ambientImageRead;
    private int occlusionLimit = DEFAULT_OCCLUSION_LIMIT;
    private final LightCulling culling = new LightCulling();
    private boolean enabled = true;
    private boolean clearLit = true;
    private boolean dither;

    // Materials of the lights by texture (null: the white texture), added draws of light2D
    private final Map<String, Material> materials = new HashMap<>();
    // The clear color drawn again, lit (Scene.clear)
    private RectangleRenderer clearRectangle;
    private final Color4f clearColor = new Color4f();

    // The frame of the engine the image was drawn in (drawn once per frame by the view)
    private long drawnFrame = -1;
    private int lastDrawnLights;
    private int lastAirLights;
    private long lastImageNanos;
    // The part of it spent placing the lights (anchors read, the boxes of the lights with shadows)
    private long lastPlaceNanos;
    // The GPU time of the image: its draws are sent when it is unbound
    private final GpuTimer gpuTimer = new GpuTimer("light image");
    private final ViewTarget viewTarget = new ViewTarget();
    // The glow in the air under a finer surface
    private final AirLightImage airImage = new AirLightImage(surfaceScaleValue, readOffsetValue);
    private boolean released;

    private final IViewLight viewLight = new ViewLight();

    // The occlusion image and its rectangle, drawn while a light with shadows is in the view
    private final OcclusionImage occlusion = new OcclusionImage();
    private final OcclusionRect occlusionRect = new OcclusionRect();
    private final Vector4f lightBox = new Vector4f();
    private boolean shadowsEnabled = true;
    private float shadowDepth;
    private EOccluderLight2D occluderLight = EOccluderLight2D.FADE;
    private EShadowEdge2D shadowEdge = EShadowEdge2D.HARD;
    private final ShaderValue occlusionUnitValue = new ShaderValue(ShaderUniforms.OCCLUSION, Integer.class,
            OCCLUSION_UNIT);
    private final Vector2f occlusionPoint = new Vector2f();
    private boolean occlusionCutWarned;
    private boolean showOcclusion;
    private int lastShadowLights;

    private Lighting2D(IView view, FrameBuffer surface) {
        this.view = Objects.requireNonNull(view, "view");
        this.surface = Objects.requireNonNull(surface, "surface");
        camera = view.camera2D();
        followView();
        imageCamera();
        readAsDrawn();
    }

    private Vector2i virtualSize() {
        return view.context().getWindow().getInfo().getVirtualSizeRef();
    }

    // The pixels of the surface per virtual pixel now
    private int surfaceScale() {
        return PixelScaleValue.OfSurface(surface.getWidth(), virtualSize().x);
    }

    // The image was drawn for the virtual size and the surface of now
    private boolean followsView() {
        Vector2i size = virtualSize();
        return grid.viewWidth() == size.x && grid.viewHeight() == size.y && grid.scale() == surfaceScale();
    }

    // The size of the image and where its pixels are, before each drawing of the image
    private void followView() {
        Vector2i size = virtualSize();
        grid.resize(size.x, size.y, surfaceScale());
        image = SizedImage(image, grid.width(), grid.height());
        grid.place(camera);
    }

    // The image of this size, in the format of the light image: the one given, or another one made in its place (null:
    // none yet)
    static FrameBuffer SizedImage(FrameBuffer image, int width, int height) {
        if (image != null) {
            if (image.getWidth() == width && image.getHeight() == height)
                return image;
            // The draws asked before may read it
            GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);
            image.unload();
        }
        return new FrameBuffer(new BasicBindableObject().setQualityTexture(TextureParameters.PIXEL_ART_PARAMETERS),
                width, height, IMAGE_FORMAT, false);
    }

    // The camera of what is drawn into the image, for the view of now (followView)
    private Camera2D imageCamera() {
        if (grid.scale() == 1)
            return camera;
        gridCamera.show(camera, grid);
        return gridCamera;
    }

    // The next lit draws read the image as it is drawn now; no draw that read the one before is waiting any more
    private void readAsDrawn() {
        if (grid.scale() != readScale) {
            readScale = grid.scale();
            surfaceScaleValue.setObject(readScale);
        }
        readOffset.set(grid.readOffset());
    }

    // ---- Ambient ----

    /**
     * The light of what no light reaches, given in sRGB (the alpha ignored): black for a dark room, white (the
     * default) for no darkening. A part of the world has its own by a zone ({@link #addAmbientZone}).
     */
    public Lighting2D setAmbient(Color4f color) {
        Objects.requireNonNull(color, "color");
        ambient.set(color.x, color.y, color.z, color.w);
        ambientLinear.set(Light2D.ToLinear(color.x), Light2D.ToLinear(color.y), Light2D.ToLinear(color.z));
        ambientClear[0] = ambientLinear.x;
        ambientClear[1] = ambientLinear.y;
        ambientClear[2] = ambientLinear.z;
        return this;
    }

    /** A copy of the ambient light, in sRGB. */
    public Color4f getAmbient() {
        return new Color4f(ambient.x, ambient.y, ambient.z, ambient.w);
    }

    /**
     * Adds a zone where the ambient light is another one, drawn from the next drawing of the light image on: false
     * when it is already in this lighting.
     * @throws IllegalArgumentException when it is in another lighting
     * @throws IllegalStateException when this lighting was released with its view
     */
    public boolean addAmbientZone(AmbientLightZone2D zone) {
        checkAlive();
        return ambientZones.add(zone);
    }

    /** Removes a zone of ambient light: false when it is not in this lighting. */
    public boolean removeAmbientZone(AmbientLightZone2D zone) {
        return ambientZones.remove(zone);
    }

    /** The zones of ambient light of this lighting, in the order they were added, read only. */
    public List<AmbientLightZone2D> ambientZones() {
        return ambientZones.zones();
    }

    /** Zones of ambient light turned on and in the view at the last drawing of the image. */
    public int lastDrawnAmbientZones() {
        return ambientDrawing.visibleCount();
    }

    // ---- Camera ----

    /**
     * The camera whose view is lit, and the one whose draws are lit by default (INHERIT): the 2D camera of the view at
     * first. A drawing into the light image goes through the camera it is given (Light2D.draw, ILightImageDrawer),
     * which can be another one.
     */
    public Lighting2D setCamera(Camera2D camera) {
        this.camera = Objects.requireNonNull(camera, "camera");
        return this;
    }

    public Camera2D getCamera() {
        return camera;
    }

    // ---- Lights ----

    /**
     * Adds a light, drawn from the next drawing of the image on: false when it is already in this lighting.
     * @throws IllegalArgumentException when it is in another lighting
     * @throws IllegalStateException when this lighting was released with its view
     */
    public boolean add(Light2D light) {
        checkAlive();
        return lights.add(light);
    }

    /** Removes a light: false when it is not in this lighting. */
    public boolean remove(Light2D light) {
        return lights.remove(light);
    }

    /** The lights of this lighting, read only: their data stay readable (shadows, normal maps). */
    public List<Light2D> lights() {
        return lights.lights();
    }

    /**
     * A free drawing into the light image, after the lights, at each drawing of the image.
     * @throws IllegalStateException when this lighting was released with its view
     */
    public Lighting2D addImageDrawer(ILightImageDrawer drawer) {
        checkAlive();
        drawers.add(Objects.requireNonNull(drawer, "drawer"));
        return this;
    }

    public boolean removeImageDrawer(ILightImageDrawer drawer) {
        return drawers.remove(drawer);
    }

    // ---- Occluders ----

    /**
     * Adds a grid that stops the light of the lights with shadows, read at each drawing of the occlusion image: false
     * when it is already in this lighting. A grid can be in several lightings.
     * @throws IllegalStateException when this lighting was released with its view
     */
    public boolean addOccluderGrid(IOccluderGrid2D grid) {
        checkAlive();
        Objects.requireNonNull(grid, "grid");
        if (occluderGrids.contains(grid))
            return false;
        occluderGrids.add(grid);
        return true;
    }

    public boolean removeOccluderGrid(IOccluderGrid2D grid) {
        return occluderGrids.remove(grid);
    }

    /** The occluder grids of this lighting, read only. */
    public List<IOccluderGrid2D> occluderGrids() {
        return occluderGridsView;
    }

    /**
     * Adds an occluder, drawn from the next drawing of the occlusion image on: false when it is already in this
     * lighting.
     * @throws IllegalArgumentException when it is in another lighting
     * @throws IllegalStateException when this lighting was released with its view
     */
    public boolean addOccluder(Occluder2D occluder) {
        checkAlive();
        return occluders.add(occluder);
    }

    /** Removes an occluder: false when it is not in this lighting. */
    public boolean removeOccluder(Occluder2D occluder) {
        return occluders.remove(occluder);
    }

    /** The occluders of this lighting, read only. */
    public List<Occluder2D> occluders() {
        return occluders.occluders();
    }

    /**
     * A free drawing into the occlusion image, after the grids and the occluders, at each drawing of the image.
     * @throws IllegalStateException when this lighting was released with its view
     */
    public Lighting2D addOcclusionDrawer(IOcclusionDrawer drawer) {
        checkAlive();
        occlusionDrawers.add(Objects.requireNonNull(drawer, "drawer"));
        return this;
    }

    public boolean removeOcclusionDrawer(IOcclusionDrawer drawer) {
        return occlusionDrawers.remove(drawer);
    }

    /**
     * The largest side of the occlusion image, in pixels (DEFAULT_OCCLUSION_LIMIT; bounded by the largest texture of
     * the GPU): the view and the boxes of the visible lights with shadows above it are cut around the view (a warning
     * once), nothing occludes outside.
     */
    public Lighting2D setOcclusionLimit(int limit) {
        if (limit <= 0)
            throw new IllegalArgumentException("The limit of the occlusion image is more than 0: " + limit);
        occlusionLimit = limit;
        return this;
    }

    public int getOcclusionLimit() {
        return occlusionLimit;
    }

    /**
     * True (the default): the lights with shadows are stopped by the occluders; false: no occlusion image is drawn,
     * every light lights as without shadows (to compare, or on a weak GPU).
     */
    public Lighting2D setShadowsEnabled(boolean shadowsEnabled) {
        this.shadowsEnabled = shadowsEnabled;
        return this;
    }

    public boolean isShadowsEnabled() {
        return shadowsEnabled;
    }

    /**
     * How deep the light of its lights with shadows goes into an occluder, in pixels of the camera at zoom 1 (world
     * units x its pixels per unit), measured from the nearest face it lights, for the lights without their own
     * (Light2D.setShadowDepth): 0 (the default) keeps the walls dark, 16 lights their face and fades to nothing over 16
     * pixels.
     */
    public Lighting2D setShadowDepth(float depth) {
        if (!(depth >= 0f) || Float.isInfinite(depth))
            throw new IllegalArgumentException("The shadow depth of a lighting is 0 or more: " + depth);
        shadowDepth = depth;
        return this;
    }

    public float getShadowDepth() {
        return shadowDepth;
    }

    /** The depth in occluders used for this light, in pixels at zoom 1: its own, or the one of this lighting. */
    public float shadowDepthOf(Light2D light) {
        float own = light.getShadowDepth();
        return own >= 0f ? own : shadowDepth;
    }

    /**
     * How the light of its lights with shadows looks in the occluders, for the lights without their own
     * (Light2D.setOccluderLight): FADE by default, dark walls as long as the shadow depth is 0.
     */
    public Lighting2D setOccluderLight(EOccluderLight2D occluderLight) {
        this.occluderLight = Objects.requireNonNull(occluderLight, "occluderLight");
        return this;
    }

    public EOccluderLight2D getOccluderLight() {
        return occluderLight;
    }

    /** The look a light has in the occluders: its own, or the one of this lighting. */
    public EOccluderLight2D occluderLightOf(Light2D light) {
        EOccluderLight2D own = light.getOccluderLight();
        return own != null ? own : occluderLight;
    }

    /**
     * The edge of the shadows cast by its lights, for the lights without their own (Light2D.setShadowEdge): HARD by
     * default. SMOOTH costs more GPU time on every pixel these lights reach.
     */
    public Lighting2D setShadowEdge(EShadowEdge2D shadowEdge) {
        this.shadowEdge = Objects.requireNonNull(shadowEdge, "shadowEdge");
        return this;
    }

    public EShadowEdge2D getShadowEdge() {
        return shadowEdge;
    }

    /** The edge of the shadows a light casts: its own, or the one of this lighting. */
    public EShadowEdge2D shadowEdgeOf(Light2D light) {
        EShadowEdge2D own = light.getShadowEdge();
        return own != null ? own : shadowEdge;
    }

    /**
     * Whether this light is stopped by the occluders now: it has shadows, the shadows of this lighting are on and the
     * occlusion image was drawn for this frame (a light with shadows in the view).
     */
    public boolean isShadowed(Light2D light) {
        return light.castsShadows() && shadowsEnabled && occlusion.isDrawn();
    }

    /** The occlusion image, read only: its texture, rectangle and scale, for the shader of a light of a game. */
    public IOcclusion2D occlusion() {
        return occlusion;
    }

    /**
     * A debug view: the occlusion image drawn in translucent red over the surface of the view, HUD included, at the
     * end of its drawing (the command light show occlusion); off by default.
     */
    public Lighting2D setShowOcclusion(boolean showOcclusion) {
        this.showOcclusion = showOcclusion;
        return this;
    }

    public boolean isShowOcclusion() {
        return showOcclusion;
    }

    /** Visible lights with shadows at the last drawing of the image (0: no occlusion image drawn). */
    public int lastShadowLights() {
        return lastShadowLights;
    }

    /** Occluders turned on drawn into the occlusion image at its last drawing. */
    public int lastOccluders() {
        return occlusion.lastOccluders();
    }

    /** Opaque cells of the grids drawn into the occlusion image at its last drawing. */
    public int lastOcclusionCells() {
        return occlusion.lastCells();
    }

    /** Rectangles drawn for the cells of the grids at the last drawing (the cells of a row merged). */
    public int lastOcclusionRects() {
        return occlusion.lastRects();
    }

    // ---- Reception ----

    /** A lighting turned off lights nothing (every draw as without lighting); its image is still drawn. */
    public Lighting2D setEnabled(boolean enabled) {
        this.enabled = enabled;
        return this;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * True (the default): the clear of the view (Scene.clear) is lit like the world, its color drawn again over the
     * view; false: cleared as it is, in full light.
     */
    public Lighting2D setClearLit(boolean clearLit) {
        this.clearLit = clearLit;
        return this;
    }

    public boolean isClearLit() {
        return clearLit;
    }

    /**
     * A 4 x 4 ordered dither of one step of 8 bits on the lit draws, against the bands of the dark gradients of the
     * light; off by default.
     */
    public Lighting2D setDither(boolean dither) {
        this.dither = dither;
        ditherValue.setObject(dither ? 1 : 0);
        return this;
    }

    public boolean isDither() {
        return dither;
    }

    // ---- Image ----

    /**
     * Draws the light image again, now: for a view that moves the camera of the lighting after it started drawing its
     * surface (the image is otherwise drawn once per frame, before the world). The target bound, the viewport of the
     * view and its scissor are given back.
     */
    public void render() {
        checkAlive();
        long start = System.nanoTime();
        // Drawn now: not again at the start of this frame
        drawnFrame = Batches2D.of(view.engine()).frame();
        followView();
        viewTarget.save();
        DrawBatch2D batch = view.batch2D();
        Camera2D drawing = imageCamera();
        // Each light placed once: its anchor read once for the occlusion and for its drawing
        int placed = placeLights(drawing);
        lastPlaceNanos = System.nanoTime() - start;
        culling.viewOf(drawing);
        boolean zones = ambientDrawing.place(culling) > 0;

        boolean timed = false;
        if (shadowsEnabled && lastShadowLights > 0) {
            finishOcclusionRect();
            // The draws asked before go to their target, then the occlusion is measured with the lights
            occlusion.bindForDrawing(occlusionRect);
            gpuTimer.begin();
            timed = true;
            viewTarget.drawInto(occlusionRect.width(), occlusionRect.height());
            occlusion.draw(this, batch, drawing, occlusionRect, occluderGrids, occluders, occlusionDrawers);
        } else {
            occlusion.skip();
        }

        if (zones) {
            // The draws asked before, which may read this image, are sent before it changes
            ambientDrawing.ensureImage(image.getWidth(), image.getHeight());
            ambientDrawing.image().bindFrameBuffer();
            if (!timed) {
                gpuTimer.begin();
                timed = true;
            }
            viewTarget.drawInto(image.getWidth(), image.getHeight());
            glClearBufferfv(GL_COLOR, 0, ambientClear);
            ambientDrawing.draw(batch, drawing, ambientLinear);
            ambientDrawing.image().unbindFrameBuffer();
        }

        // The draws asked before (or the occlusion, or the zones) go to their target
        image.bindFrameBuffer();
        // No draw waiting any more: the next ones read what is drawn now
        ambientImageRead = zones;
        readAsDrawn();
        if (!timed)
            gpuTimer.begin();
        viewTarget.drawInto(image.getWidth(), image.getHeight());
        // The clear color of the view is a global state it keeps: not touched
        glClearBufferfv(GL_COLOR, 0, ambientClear);
        ambientDrawing.draw(batch, drawing, ambientLinear);

        lastDrawnLights = drawLights(batch, drawing, placed);
        for (int i = 0; i < drawers.size(); ++i) {
            KeepOrder(batch);
            drawers.get(i).drawLights(this, batch, drawing);
        }

        // The lights sent into the image
        image.unbindFrameBuffer();
        gpuTimer.end();
        viewTarget.giveBack();
        lastImageNanos = System.nanoTime() - start;
        view.engine().stats().countLightImage(lights.size(), lastDrawnLights, lastImageNanos, lastPlaceNanos,
                gpuTimer.lastNanos());
    }

    /** Lights in this lighting, turned off or not. */
    public int lightCount() {
        return lights.size();
    }

    /**
     * The width of the light image in pixels: the virtual width of the view, and a pixel more on each side when its
     * surface is finer (ESurfaceResolution.WINDOW).
     */
    public int imageWidth() {
        return image.getWidth();
    }

    /** The height of the light image in pixels, as imageWidth: the virtual height, and a pixel more on each side. */
    public int imageHeight() {
        return image.getHeight();
    }

    // Places the lights turned on, even those that give no light to the image (their glow in the air is drawn there,
    // drawAir), and grows the occlusion rectangle to the visible lights with shadows: the count of the copy drawn
    private int placeLights(Camera2D drawing) {
        occlusionRect.viewOf(drawing, image.getWidth(), image.getHeight());
        lastShadowLights = 0;
        int count = lights.startDrawing();
        for (int i = 0; i < count; ++i) {
            Light2D light = lights.drawnAt(i);
            if (light == null || !light.isEnabled())
                continue;

            Vector2fc at = light.placeForDrawing();
            if (!light.castsShadows() || (light.getIntensity() == 0f && light.getAirIntensity() == 0f))
                continue;
            // Without a box: shadowed inside the view only
            if (!light.bounds(at.x(), at.y(), lightBox)) {
                ++lastShadowLights;
                continue;
            }
            if (!occlusionRect.touchesView(lightBox.x, lightBox.y, lightBox.z, lightBox.w))
                continue;
            occlusionRect.include(lightBox.x, lightBox.y, lightBox.z, lightBox.w);
            ++lastShadowLights;
        }
        return count;
    }

    // The rectangle in whole pixels, cut to the limit and to the largest texture
    private void finishOcclusionRect() {
        int limit = Math.min(occlusionLimit, occlusion.maxTextureSize());
        if (occlusionRect.finish(limit) && !occlusionCutWarned) {
            occlusionCutWarned = true;
            Logger.Warn(Logger.CATEGORY_GL, "The occlusion image of the lighting of " + view.getClass().getSimpleName()
                    + " is cut to " + limit + " pixels around the view: the lights with shadows reach too far "
                    + "(Lighting2D.setOcclusionLimit)");
        }
    }

    // The lights of the copy placed by placeLights (a light added since is drawn from the next image on)
    private int drawLights(DrawBatch2D batch, Camera2D drawing, int count) {
        culling.viewOf(drawing);
        int drawn = 0;
        for (int i = 0; i < count; ++i) {
            Light2D light = lights.drawnAt(i);
            if (light == null || !light.isEnabled())
                continue;

            Vector2fc at = light.getDrawnPosition();
            if (light.getIntensity() == 0f || !culling.visible(light, at.x(), at.y()))
                continue;

            light.draw(this, batch, drawing, at.x(), at.y(), light.getIntensity());
            ++drawn;
        }
        return drawn;
    }

    /**
     * Draws again, added over the surface of the view, the lights that have an intensity in the air
     * (Light2D.setAirIntensity), at the place they were drawn in the image: their glow in the air. Called by the view
     * after the world and before its HUD (the HUD stays over it), its surface bound; nothing otherwise. Under a surface
     * finer than the light image (ESurfaceResolution.WINDOW), the glow keeps the pixels of that image: it is drawn at
     * its size, then added at once. In GAMMA, the linear light is added to the stored sRGB values (an approximation).
     */
    public void drawAir() {
        checkAlive();
        lastAirLights = 0;
        if (!enabled || !surface.isBound())
            return;

        DrawBatch2D batch = view.batch2D();
        boolean fine = grid.scale() > 1;
        Camera2D drawing = fine ? gridCamera : camera;
        culling.viewOf(drawing);
        int count = lights.startDrawing();
        for (int i = 0; i < count; ++i) {
            Light2D light = lights.drawnAt(i);
            if (light == null || !light.isEnabled() || light.getAirIntensity() == 0f)
                continue;

            Vector2fc at = light.placeOfImage();
            if (!culling.visible(light, at.x(), at.y()))
                continue;

            // Over the whole world, whatever its layers
            if (lastAirLights == 0) {
                KeepOrder(batch);
                if (fine) {
                    viewTarget.save();
                    airImage.begin(viewTarget, image.getWidth(), image.getHeight());
                }
            }
            light.draw(this, batch, drawing, at.x(), at.y(), light.getAirIntensity());
            ++lastAirLights;
        }
        if (lastAirLights == 0)
            return;
        if (fine)
            airImage.end(viewTarget);
        // Under the whole HUD
        KeepOrder(batch);
    }

    // In a sorted view, the draws asked so far stay under the next ones whatever their layers: a barrier. Not sorted,
    // the draws keep their order by themselves
    static void KeepOrder(DrawBatch2D batch) {
        if (batch.getDrawSortKey() != null)
            batch.flush();
    }

    /**
     * The light image: linear, RGBA16F, at the virtual size of the view, and a pixel more on each side when its surface
     * is finer (ESurfaceResolution.WINDOW): it then shows the view moved to the nearest whole pixel of the world.
     * Another object once that size changed: call this again at each use.
     */
    public IRenderTextureBindable getImage() {
        return image;
    }

    /** Lights drawn into the image at its last drawing (the others turned off, or out of the view). */
    public int lastDrawnLights() {
        return lastDrawnLights;
    }

    /** Lights drawn in the air at the last drawAir. */
    public int lastAirLights() {
        return lastAirLights;
    }

    /** CPU time of the last drawing of the image, in milliseconds (the GPU works later). */
    public double lastImageMillis() {
        return lastImageNanos / 1_000_000.0;
    }

    /**
     * The part of lastImageMillis spent placing the lights, in milliseconds: every light turned on is placed (its
     * anchor read), in the view or not, and the box of a light with shadows is read.
     */
    public double lastPlaceMillis() {
        return lastPlaceNanos / 1_000_000.0;
    }

    /**
     * GPU time of a recent drawing of the image, in milliseconds, known a few frames late (never waited for): -1
     * before the first result.
     */
    public double lastImageGpuMillis() {
        return gpuTimer.lastMillis();
    }

    /**
     * GPU time of a recent drawing of the glow in the air (drawAir) into its image, in milliseconds, known a few frames
     * late: -1 before the first result, without glow, and when it is drawn straight on the surface (a surface of the
     * virtual size), which is not measured.
     */
    public double lastAirGpuMillis() {
        return grid.scale() > 1 && lastAirLights > 0 ? airImage.gpuMillis() : -1;
    }

    // The material of the lights of this texture (null: none), made at its first use, freed with the lighting
    Material lightMaterial(String texture) {
        Material material = materials.get(texture);
        if (material == null) {
            material = new Material(EngineResources.LIGHT_2D);
            material.setMainTexture(texture == null ? EngineResources.WHITE_TEXTURE : texture);
            material.setBlendMode(EBlendMode.ADDITIVE);
            material.retain();
            materials.put(texture, material);
        }
        return bindOcclusion(material);
    }

    /**
     * Gives the material of a light of a game the occlusion image of this lighting: the uniform mlOcclusion
     * (utils/shadow2D.glsl) on {@link #OCCLUSION_UNIT}, and the texture of the image on that unit, changed when the
     * image grows. Called in {@link Light2D#draw} before the state of the material is asked, at each drawing. A
     * material serves one lighting: given to another, it keeps the image of the first until the other draws its own.
     * Main thread.
     * @return the material given
     */
    public Material bindOcclusion(Material material) {
        Objects.requireNonNull(material, "material");
        if (!material.hasShaderValue(ShaderUniforms.OCCLUSION))
            material.putOptionalValue(occlusionUnitValue);
        // A larger occlusion image is another texture
        IRenderTextureBindable occlusionTexture = occlusion.texture();
        if (occlusionTexture != null && material.getTextureChannel(OCCLUSION_UNIT) != occlusionTexture)
            material.setTextureChannel(occlusionTexture, OCCLUSION_UNIT);
        return material;
    }

    /**
     * The shadow of a light drawn at (x, y) world units, as the attribute aShadow of BatchFormats.LIGHT: its center in
     * texels of the occlusion image (IOcclusion2D.toOcclusion), its depth in occluders (shadowDepthOf) in the same
     * texels (0 for the look DARK; -(depth + 1) for a SMOOTH edge, shadowEdgeOf), and how many of them make a pixel of
     * the camera at zoom 1, negative for the look LIT (a shader tests w != 0, not w > 0). Given as they are to the
     * functions of utils/shadow2D.glsl. Zeros and false when it is not shadowed now ({@link #isShadowed}): its shader
     * does not read the occlusion image. Called in {@link Light2D#draw}. Main thread.
     */
    public boolean shadowOf(Light2D light, float x, float y, Vector4f out) {
        if (!isShadowed(light)) {
            out.set(0f, 0f, 0f, 0f);
            return false;
        }
        occlusion.toOcclusion(x, y, occlusionPoint);
        EOccluderLight2D look = occluderLightOf(light);
        out.set(occlusionPoint.x, occlusionPoint.y,
                PackDepth(look == EOccluderLight2D.DARK ? 0f : shadowDepthOf(light) * occlusion.zoom(),
                        shadowEdgeOf(light)),
                look == EOccluderLight2D.LIT ? -occlusion.zoom() : occlusion.zoom());
        return true;
    }

    // The depth in occluders and the edge of the shadows in one number, read back by utils/shadow2D.glsl: the depth is
    // 0 or more, so a smooth edge is below 0 whatever it is
    static float PackDepth(float depth, EShadowEdge2D edge) {
        return edge == EShadowEdge2D.SMOOTH ? -(depth + 1f) : depth;
    }

    private void checkAlive() {
        if (released)
            throw new IllegalStateException("The lighting of " + view.getClass().getSimpleName()
                    + " was released with its view");
    }

    // ---- Engine ----

    private void frameStarted() {
        if (released)
            return;

        // Drawn by the view before its surface followed the window: its pixels are at other places
        if (Batches2D.of(view.engine()).frame() != drawnFrame || !followsView())
            render();
    }

    // The clear color drawn over the whole view, lit: the clear is no draw, it would stay in full light
    private void cleared(float[] color) {
        if (released || !enabled || !clearLit || !surface.isBound())
            return;

        if (clearRectangle == null) {
            clearRectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            clearRectangle.setColorMode(clearColor);
            clearRectangle.setReferenceCamera(view.screenCamera2D());
            clearRectangle.setBlendMode(EBlendMode.NONE);
            clearRectangle.setLightReception(ELightReception2D.FULL);
            clearRectangle.setViewCulling(false);
            clearRectangle.setPosition(new Vector2f(0f, 0f));
        }
        // In virtual pixels, whatever the surface
        Vector2i size = virtualSize();
        clearRectangle.setSizePix(size.x, size.y);
        clearColor.set(color[0], color[1], color[2], color[3]);
        clearRectangle.display();
        // Sorted, a draw of a lower layer or state would go under the background: a barrier, as the clear itself
        if (view.batch2D().getDrawSortKey() != null)
            GLContext.FlushCurrentDraws(GLContext.CAUSE_CLEAR);
    }

    private void surfaceEnding() {
        if (released || !showOcclusion || !surface.isBound() || !occlusion.isDrawn())
            return;
        KeepOrder(view.batch2D());
        occlusion.drawOverlay(view.batch2D(), view.screenCamera2D(), grid);
    }

    private void release() {
        if (released)
            return;

        released = true;
        lights.clear();
        drawers.clear();
        occluderGrids.clear();
        occluders.clear();
        occlusionDrawers.clear();
        for (Material material : materials.values())
            material.release();
        materials.clear();
        if (clearRectangle != null) {
            clearRectangle.unload();
            clearRectangle = null;
        }
        gpuTimer.release();
        occlusion.release();
        ambientDrawing.release();
        airImage.release();
        ambientImageRead = false;
        image.unload();
    }

    private final class ViewLight implements IViewLight {
        @Override
        public int mode(ELightReception2D reception, ShaderValue projection, ShaderValue viewValue) {
            if (released || !enabled || !surface.isBound())
                return LightModes.NONE;

            boolean lightingCamera = projection == camera.getProjection() && viewValue == camera.getView();
            return LightModes.Resolve(reception, true, lightingCamera);
        }

        @Override
        public int shaderMode(int mode) {
            return readsAmbientImage(mode) ? LightModes.FULL : mode;
        }

        @Override
        public void send(Shader program, int mode) {
            FrameBuffer read = readsAmbientImage(mode) ? ambientDrawing.image() : image;
            read.bindRenderTexture(IMAGE_UNIT);
            SendIfPresent(program, imageUnitValue);
            SendIfPresent(program, ambientValue);
            SendIfPresent(program, ditherValue);
            SendIfPresent(program, surfaceScaleValue);
            SendIfPresent(program, readOffsetValue);
        }

        private boolean readsAmbientImage(int mode) {
            return mode == LightModes.AMBIENT && ambientImageRead;
        }
    }

    private static void SendIfPresent(Shader program, ShaderValue value) {
        int location = program.location(value.getName());
        if (location != -1)
            program.sendValue(location, value);
    }

    private static final class Access implements LightAccess.ILightingAccess {
        @Override
        public Lighting2D create(IView view, FrameBuffer surface) {
            return new Lighting2D(view, surface);
        }

        @Override
        public IViewLight viewLight(Lighting2D lighting) {
            return lighting.viewLight;
        }

        @Override
        public void frameStarted(Lighting2D lighting) {
            lighting.frameStarted();
        }

        @Override
        public void cleared(Lighting2D lighting, float[] clearColor) {
            lighting.cleared(clearColor);
        }

        @Override
        public void surfaceEnding(Lighting2D lighting) {
            lighting.surfaceEnding();
        }

        @Override
        public void release(Lighting2D lighting) {
            lighting.release();
        }
    }
}
