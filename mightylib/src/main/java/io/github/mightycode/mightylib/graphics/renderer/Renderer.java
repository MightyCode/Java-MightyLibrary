package io.github.mightycode.mightylib.graphics.renderer;

import io.github.mightycode.mightylib.graphics.GLResources;
import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.ViewCullBounds;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchStateTable;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.Cutout2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal.CutoutAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal.CutoutModes;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.internal.LightAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.internal.LightModes;
import io.github.mightycode.mightylib.graphics.renderer.internal.PixelScaleValue;
import io.github.mightycode.mightylib.graphics.renderer.internal.RendererAccess;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.utils.IDisplayable;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.graphics.shader.Shader;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.resources.texture.Texture;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.camera.Camera;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.UUID;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.Collections;
import java.util.Objects;
import java.util.Set;


/**
 * Base of every renderer: draws something with a Material (program, common values, textures, OpenGL state). Holds
 * what is its own: the transform (model matrix), the reference camera, the visibility, and its own values of uniforms
 * (overrides: the generic matrices, the color, and every value added through this renderer), which win over those of
 * its material. It has no geometry: MeshRenderer draws one Mesh, ModelRenderer a model.
 * <p>
 * Created with a shader name, a renderer has a material of its own; setMaterial (or a constructor that takes a
 * Material) shares one between renderers. The setters of the state (setDepthTest, setBlendMode...) write into the
 * material: shared, they change all its renderers.
 *
 * <p>Hooks of a subclass: draw (the geometry), updateShader (bind and send before draw), applyRenderState, display
 * (a condition, then super), unload (release, then super), and the setters whose change it must follow
 * (setPosition, setRotationZ, position, setColorMode, setNoColorNoTextureMode, setFaceCulling: call super).
 * display() calls them in this order: applyRenderState, program in use, updateShader, draw.
 * The state of the renderer is reached through methods only.
 */
public abstract class Renderer extends UUID implements IDisplayable, IUniformTarget {
    // Belong to the engine of the view that creates the renderer
    private final GLResources glResources = Views.engine().glResources();
    private final Resources resources = Views.engine().resources();

    private Camera referenceCamera;
    // The camera of the view when the renderer was made (2D or 3D after its material), until setReferenceCamera
    private final Camera viewCamera;
    // Multiplies the local coordinates after the scale (setModelUnit)
    private float modelUnit = 1f;

    private final Vector3f position;
    // Argument of setPosition given by setX/setY/setZ, reused so that moving a renderer allocates nothing
    private final Vector3f positionArgument = new Vector3f();
    private final Vector3f scale;
    private final Vector3f rotation;
    private float angle;

    private final Matrix4f model;

    private boolean visible;

    // View culling of its batched draws (on by default), and its margin in world units (vertices moved by a shader)
    private boolean viewCulling = true;
    private float viewCullMargin;

    // Retained until unload (shared with its other renderers)
    private Material material;
    private boolean materialReleased;
    // The material of the draws instead of its own when not null (set by the engine through RendererAccess), retained
    private Material drawMaterial;

    static {
        RendererAccess.setRenderer(Renderer::setDrawMaterial);
    }

    /*
     * Every value of this renderer, sent again at each draw after those of the material (filtered by the program,
     * which skips unchanged ones): the program can change at any time (fallback while loading, hot reload) and has
     * none of them at first.
     */
    private final UniformValues overrides = new UniformValues();
    // 1 when the draw is linear: sent with the other values
    private final ShaderValue linearColors;
    private final ShaderValue lightModeValue;
    private ELightReception2D lightReception = ELightReception2D.INHERIT;
    // The light mode of the draw alone being drawn (applyRenderState)
    private int drawnLightMode;
    private final ShaderValue cutoutModeValue;
    private final ShaderValue glowValue;
    // The cutout mode of the draw alone being drawn (applyRenderState)
    private int drawnCutoutMode;
    // Size of the viewport of the draw, in pixels: sent with the other values
    private final Vector2f viewportSize = new Vector2f();
    // Its pixels per virtual pixel
    private final PixelScaleValue pixelScale = new PixelScaleValue();
    // Tint of a program of texture (white: unchanged), sent by every renderer so that no draw keeps the tint of
    // another renderer of the same program; the vertex color of a batched draw
    private final Color4f tint = new Color4f(1f, 1f, 1f, 1f);
    private int tintRGBA = 0xFFFFFFFF;
    private final ShaderValue tintValue = new ShaderValue(ShaderUniforms.TINT, Color4f.class, tint);
    // Flash of a program of texture (none at first), sent by every renderer like the tint
    private final FlashValue flash = new FlashValue();

    // The values a batched draw gives itself: a renderer with others is drawn alone
    static final Set<String> BATCH_HANDLED_VALUES = Set.of(ShaderUniforms.PROJECTION, ShaderUniforms.VIEW,
            ShaderUniforms.MODEL, ShaderUniforms.COLOR, ShaderUniforms.LINEAR_COLORS, ShaderUniforms.VIEWPORT_SIZE,
            ShaderUniforms.TINT, ShaderUniforms.FLASH, ShaderUniforms.LIGHT_MODE, ShaderUniforms.CUTOUT_MODE,
            ShaderUniforms.GLOW, ShaderUniforms.PIXEL_SCALE);

    // Order of the draw in a sorted view (setLayer, setSortDepth)
    private int layer;
    private float sortDepth;
    // Its values checked for a batched draw, at this version of them
    private int checkedOverridesVersion = -1;
    private boolean overridesBatchable;
    private ShaderValue projectionValue;
    private ShaderValue viewValue;
    private ShaderValue colorValue;

    /*
     * A material of its own, of the program of the shader (the fallback one when it failed); the
     * tag of the shader chooses the default camera (2D or 3D) and the default depth state (2D: neither test nor write).
     */
    protected Renderer(String shaderName) {
        this(new Material(shaderName));
    }

    /*
     * Draws with the material, retained until unload (shared with the other renderers that have it); its tag chooses
     * the default camera (2D or 3D).
     */
    protected Renderer(Material material) {
        this.material = material;
        material.retain();
        boolean in2D = material.isDimension2D();

        model = new Matrix4f().identity();

        visible = true;

        position = new Vector3f();
        scale = new Vector3f(1f);
        rotation = new Vector3f();

        // Generic matrices: sent at each draw when the current program uses them. A view without camera (the engine
        // itself, a scene before its launch) refuses the renderer: the material is given back first, nothing kept
        try {
            viewCamera = ViewCamera(in2D);
        } catch (IllegalStateException e) {
            material.release();
            throw e;
        }
        putOptionalValue(ShaderUniforms.PROJECTION, viewCamera.getProjection());
        putOptionalValue(ShaderUniforms.VIEW, viewCamera.getView());

        applyModel();

        putOptionalValue(ShaderUniforms.MODEL,
                new ShaderValue(ShaderUniforms.MODEL, Matrix4f.class, model));
        // Color space of the draw, resolved at each draw: a shader without the uniform draws in gamma
        linearColors = new ShaderValue(ShaderUniforms.LINEAR_COLORS, Integer.class, 0);
        putOptionalValue(ShaderUniforms.LINEAR_COLORS, linearColors);
        // Light of the draw (2D lighting), resolved at each draw: a shader without the uniform is never lit
        lightModeValue = new ShaderValue(ShaderUniforms.LIGHT_MODE, Integer.class, LightModes.NONE);
        putOptionalValue(ShaderUniforms.LIGHT_MODE, lightModeValue);
        // Cutout of the draw (cutout image of the view), resolved at each draw: a shader without it is never cut
        cutoutModeValue = new ShaderValue(ShaderUniforms.CUTOUT_MODE, Integer.class, CutoutModes.NONE);
        putOptionalValue(ShaderUniforms.CUTOUT_MODE, cutoutModeValue);
        // Its glow, known before each draw (GlowDraws)
        glowValue = new ShaderValue(ShaderUniforms.GLOW, Float.class, 0f);
        putOptionalValue(ShaderUniforms.GLOW, glowValue);
        putOptionalValue(ShaderUniforms.VIEWPORT_SIZE,
                new ShaderValue(ShaderUniforms.VIEWPORT_SIZE, Vector2f.class, viewportSize));
        putOptionalValue(ShaderUniforms.PIXEL_SCALE, pixelScale.uniform());
        putOptionalValue(ShaderUniforms.TINT, tintValue);
        putOptionalValue(ShaderUniforms.FLASH, flash.uniform());
    }

    /**
     * The tint multiplied with what a program of texture draws (ShaderUniforms.TINT, sRGB, copied): white draws the
     * texture unchanged. A program without the uniform ignores it.
     */
    protected final void setTintColor(Color4f color) {
        Objects.requireNonNull(color, "color");
        tint.setR(color.getR());
        tint.setG(color.getG());
        tint.setB(color.getB());
        tint.setA(color.getA());
        tintRGBA = tint.toIntRGBA();
        tintValue.markChanged();
    }

    /** See {@link #setTintColor}: the tint of this renderer, not to be modified. */
    protected final Color4f tintColor() {
        return tint;
    }

    /**
     * The flash of what a program of texture draws (ShaderUniforms.FLASH): mixed towards the color (sRGB, copied, its
     * alpha ignored) after the tint and before the light, its transparency kept. A program without the uniform ignores
     * it. For an {@link IFlashable} renderer.
     * @param amount from 0 (unchanged) to 1 (the color alone), limited to them
     * @throws IllegalArgumentException the amount is NaN
     */
    protected final void setFlashColor(Color4f color, float amount) {
        flash.set(color, amount);
    }

    /** See {@link #setFlashColor}: no flash anymore. */
    protected final void clearFlashColor() {
        flash.clear();
    }

    protected final Resources resources() {
        return resources;
    }

    protected final GLResources glResources() {
        return glResources;
    }

    /**
     * The shared texture of the TextureData of this name, referenced (urgent) until released: an unknown name gives
     * the fallback element of the textures, shared by every unknown name instead of a copy each.
     */
    protected final Texture acquireTexture(String name) {
        return (Texture) glResources.acquire(resources.getResourceOrFallback(TextureData.class, name), true);
    }

    // The camera given to setReferenceCamera, null when the default camera of the view is used
    protected final Camera getReferenceCamera() {
        return referenceCamera;
    }

    // The camera of the current view a renderer of this dimension draws with by default; throws
    // IllegalStateException when the view has none (the engine itself, a scene before its launch)
    static Camera ViewCamera(boolean in2D) {
        IView view = Views.current();
        return in2D ? view.camera2D() : view.camera3D();
    }

    /** The camera this renderer draws with: the one given to setReferenceCamera, else the camera of its view. */
    public final Camera getCamera() {
        return referenceCamera != null ? referenceCamera : viewCamera;
    }

    /**
     * Virtual pixels per unit of the camera of this renderer (getCamera), 1 for a 3D camera: what divides the sizes
     * given in image pixels.
     */
    protected final float cameraPixelsPerUnit() {
        Camera camera = getCamera();
        return camera instanceof Camera2D ? ((Camera2D) camera).getPixelsPerUnit() : 1f;
    }

    /**
     * Image pixels per world unit of a picture drawn by this renderer: those of the texture when it declares them
     * (Texture.getPixelsPerUnit), else cameraPixelsPerUnit(); texture may be null or another picture (a frame buffer:
     * the camera). What divides the sizes given in pixels of that image.
     */
    protected final float imagePixelsPerUnit(IRenderTextureBindable texture) {
        float pixelsPerUnit = texture instanceof Texture ? ((Texture) texture).getPixelsPerUnit() : 0f;
        return pixelsPerUnit > 0f ? pixelsPerUnit : cameraPixelsPerUnit();
    }

    /**
     * Multiplies the local coordinates after the scale (1 by default), the position staying in units: a renderer
     * whose mesh is in image pixels gives 1 / cameraPixelsPerUnit().
     */
    protected final void setModelUnit(float modelUnit) {
        if (this.modelUnit == modelUnit)
            return;

        this.modelUnit = modelUnit;
        applyModel();
    }

    // A value of this renderer sent only when the current program has its uniform (not reported missing otherwise)
    protected final void putOptionalValue(String key, ShaderValue value) {
        if (!key.equals(value.getName()))
            throw new IllegalArgumentException("Optional value " + value.getName() + " put under the name " + key);
        overrides.put(value, true);
    }

    // ---- Material ----

    /** The material this renderer draws with (shared with the other renderers that have it). */
    public final Material material() {
        return material;
    }

    /**
     * Draws with this material from now on: retained, then the previous one released (freed when it was its last
     * renderer). The values of this renderer are kept, and still win over those of the material.
     */
    public final Renderer setMaterial(Material newMaterial) {
        if (newMaterial == material)
            return this;

        newMaterial.retain();
        Material previous = material;
        material = newMaterial;
        if (!materialReleased)
            previous.release();
        materialReleased = false;
        return this;
    }

    // The material of the next draws: the one set by the engine, else its own
    private Material drawn() {
        return drawMaterial != null ? drawMaterial : material;
    }

    private void setDrawMaterial(Material newMaterial) {
        if (newMaterial == drawMaterial)
            return;
        if (newMaterial != null)
            newMaterial.retain();
        Material previous = drawMaterial;
        drawMaterial = newMaterial;
        if (previous != null)
            previous.release();
    }

    // The program of the material if linked, otherwise the fallback one (failed, or still loading and then not
    // drawn), always linked
    public final Shader getShader() {
        return drawn().getShader();
    }

    // True when the current program of this renderer has this uniform
    protected final boolean hasUniform(String name) {
        return getShader().location(name) != -1;
    }

    // Send the values to the current program: those of the material, then those of this renderer (which win)
    protected final void sendShaderValues() {
        Material drawn = drawn();
        drawn.sendValues(overrides);
        overrides.send(drawn.sink(), null);
    }

    /**
     * Hook called by the scene at each frame: applies the render state, uses the program, then updateShader and
     * draw; nothing while the program or the main texture loads. A subclass rather redefines those; it may check a
     * condition or prepare its geometry, then call super.
     */
    @Override
    public void display(){
        if(visible) {
            // Its program or its texture is still on its way
            if (!drawn().isDrawable())
                return;

            DrawBatch2D batch = Views.current().batch2D();
            if (batch != null && batch.isEnabled() && submitToBatch(batch))
                return;

            // Drawn alone: the batched draws asked before are sent first (a barrier)
            GLContext.FlushCurrentDraws(getClass());
            applyRenderState();
            getShader().use();
            glowValue.setObject(GlowDraws.Before(getShader(), drawn().glowValue(), drawn().getBlendMode()));
            sendLight();
            sendCutout();
            updateShader();
            draw();
        }
    }

    // ---- 2D batch ----

    /**
     * Hook called by display when the view batches its 2D draws (DrawBatch2D, mode not OFF), before anything is
     * drawn: writes the draw in the batch (batchPlace, viewCulled: true returned without writing when culled, then
     * batchState of the place, batchColor, batchFlash, modelMatrix, DrawBatch2D.beginDraw, flash, vertex, index,
     * endDraw) and returns true, or returns false to be drawn alone (display goes on as without batch). The base
     * returns false.
     */
    protected boolean submitToBatch(DrawBatch2D batch) {
        return false;
    }

    /**
     * The state of the batched draw of this renderer (material, camera, color mode), -1 when it can't be batched:
     * batchState(batchPlace(batch)). Starts the batch: call it right before the draw is written.
     */
    protected final int batchState(DrawBatch2D batch) {
        int place = batchPlace(batch);
        return place < 0 ? -1 : batchState(place);
    }

    /**
     * The place of the batched draw of this renderer: its material part and its camera, what the view culling reads
     * (viewCulled, DrawBatch2D.formatOf), the color mode not resolved yet; -1 when it can't be batched: its own
     * values are more than the camera, the model and the color, or its material can't be batched now
     * (Material.batchPart). Starts the batch: call it right before the draw is culled and written.
     */
    protected final int batchPlace(DrawBatch2D batch) {
        if (overrides.version() != checkedOverridesVersion)
            checkOverrides();
        if (!overridesBatchable)
            return -1;

        if (!(projectionValue.getObject() instanceof Matrix4f) || !(viewValue.getObject() instanceof Matrix4f))
            return -1;

        BatchStateTable table = BatchAccess.drawBatch().stateTable(batch);
        int part = drawn().batchPart(table);
        if (part < 0)
            return -1;

        // The values themselves: a tracked camera is compared by its versions
        return table.state(part, table.camera(projectionValue, viewValue), false);
    }

    /** The state of a draw at this place (batchPlace, not culled): with the color and light modes of the draw. */
    protected final int batchState(int place) {
        return BatchStateTable.withLight(BatchStateTable.withLinear(place, resolveColorSpace().isLinear()),
                resolveLightMode());
    }

    private void checkOverrides() {
        checkedOverridesVersion = overrides.version();
        projectionValue = overrides.get(ShaderUniforms.PROJECTION);
        viewValue = overrides.get(ShaderUniforms.VIEW);
        colorValue = overrides.get(ShaderUniforms.COLOR);
        overridesBatchable = projectionValue != null && viewValue != null
                && overrides.onlyNames(BATCH_HANDLED_VALUES, batchWrittenValues());
    }

    /**
     * Hook read by batchState when the values of this renderer change: the names of its own values that its
     * submitToBatch writes in the batch itself (in the format of its batch program), besides the camera, the model
     * and the color. A renderer with other values is drawn alone. None by default.
     */
    protected Set<String> batchWrittenValues() {
        return Collections.emptySet();
    }

    /**
     * The color of the vertices of the batched draw, RGBA in an int (after batchState): the color of this renderer
     * (else of its material, else transparent, like the uniform) when its program reads the uniform color, its tint
     * otherwise (a program of texture only, white unless setTintColor).
     */
    protected final int batchColor() {
        Material drawn = drawn();
        if (!drawn.batchReadsColor())
            return tintRGBA;

        ShaderValue color = colorValue != null ? colorValue : drawn.getShaderValue(ShaderUniforms.COLOR);
        if (color == null || color.getObject() == null)
            return 0;
        if (color.getObject() instanceof Color4f)
            return ((Color4f) color.getObject()).toIntRGBA();
        if (color.getObject() instanceof Integer)
            return (Integer) color.getObject();
        return 0;
    }

    /**
     * The flash of the vertices of the batched draw (after batchState), for DrawBatch2D.flash: the flash of this
     * renderer when its program reads it (ShaderUniforms.FLASH), 0 otherwise, as when it is drawn alone.
     */
    protected final int batchFlash() {
        return flash.rgba() != 0 && drawn().batchReadsFlash() ? flash.rgba() : 0;
    }

    // ---- View culling ----

    /**
     * Its batched draws are culled when outside the view (true by default; off: always written, like Bevy's
     * NoFrustumCulling). The view culling of the engine (EngineConfig.setViewCulling2D) applies to all.
     */
    public final Renderer setViewCulling(boolean viewCulling) {
        this.viewCulling = viewCulling;
        return this;
    }

    public final boolean isViewCulling() {
        return viewCulling;
    }

    /**
     * Widens the box of its draws for the view culling by this margin in world units (vertices moved by its
     * shader: waves, wind), added to the "cullMargin" of the shaders of its material.
     */
    public final Renderer setViewCullMargin(float worldUnits) {
        if (!(worldUnits >= 0f))
            throw new IllegalArgumentException("A margin of view culling is a number >= 0, not " + worldUnits);
        viewCullMargin = worldUnits;
        return this;
    }

    public final float getViewCullMargin() {
        return viewCullMargin;
    }

    /**
     * Hook asked by viewCulled before the batched draw is written: the box of the draw, in the space of the model
     * (out.local, transformed by the model matrix) or in world units (out.world), with its margins (out.margin: a
     * stroke, anti-aliasing in pixels). Returns false without box: the draw is never culled (counted as such). The
     * base returns false.
     */
    protected boolean viewCullBounds(ViewCullBounds out) {
        return false;
    }

    /**
     * Called by submitToBatch right after batchPlace: true when the draw is outside the view, then submitToBatch
     * returns true without writing it. Asks viewCullBounds, adds the margin of this renderer (setViewCullMargin);
     * false at once when the view culling of this renderer or of the engine is off.
     */
    protected final boolean viewCulled(DrawBatch2D batch, int place) {
        if (!viewCulling || !batch.isViewCulling())
            return false;

        ViewCullBounds bounds = BatchAccess.drawBatch().cullBounds(batch, place, model, getClass());
        if (viewCullBounds(bounds))
            bounds.margin(viewCullMargin, 0f);
        else
            BatchAccess.viewCullBounds().clear(bounds, model, getClass());
        return batch.isCulled(place, bounds);
    }

    /** The model matrix of the renderer (read only): what a batched draw applies to its vertices itself. */
    protected final Matrix4fc modelMatrix() {
        return model;
    }

    /**
     * The layer of the draw for the sort key of its view (IDrawSortKey, DrawSortKeys); without key (the default
     * order), ignored. A layer does not move a draw over what is drawn after a barrier (a renderer drawn alone).
     */
    public final Renderer setLayer(int layer) {
        this.layer = layer;
        return this;
    }

    public final int getLayer() {
        return layer;
    }

    // The depth of the draw for the sort key of its view (DrawSortKeys.layerThenDepth), 0 by default
    public final Renderer setSortDepth(float sortDepth) {
        this.sortDepth = sortDepth;
        return this;
    }

    public final float getSortDepth() {
        return sortDepth;
    }

    // A lit draw alone (applyRenderState resolved its light mode): the light image and the ambient sent
    private void sendLight() {
        if (drawnLightMode == LightModes.NONE)
            return;

        Lighting2D lighting = Views.current().lighting2D();
        if (lighting != null)
            LightAccess.lighting().viewLight(lighting).send(getShader(), drawnLightMode);
    }

    // A cut draw alone (applyRenderState resolved its cutout mode): the cutout image bound and its sampler sent
    private void sendCutout() {
        if (drawnCutoutMode == CutoutModes.NONE)
            return;

        Cutout2D cutout = Views.current().cutout2D();
        if (cutout != null)
            CutoutAccess.cutout().viewCutout(cutout).send(getShader());
    }

    // The cutout mode of the next draw (CutoutModes), from its material and the cutout image of the current view
    private int resolveCutoutMode() {
        int mode = CutoutModes.Of(drawn().getCutout());
        if (mode == CutoutModes.NONE)
            return mode;
        Cutout2D cutout = Views.current().cutout2D();
        return CutoutModes.Resolve(mode, cutout != null && CutoutAccess.cutout().viewCutout(cutout).isReadable());
    }

    // Hook: sets the OpenGL state of the draw (that of the material) before the program is used; call super
    protected void applyRenderState() {
        boolean linear = resolveColorSpace().isLinear();
        drawn().renderState().apply(linear);
        linearColors.setObject(linear ? 1 : 0);
        drawnLightMode = resolveLightMode();
        lightModeValue.setObject(shaderLightMode(drawnLightMode));
        drawnCutoutMode = resolveCutoutMode();
        cutoutModeValue.setObject(drawnCutoutMode);

        GLContext context = GLContext.currentOrNull();
        if (context != null) {
            viewportSize.set(context.viewportWidth(), context.viewportHeight());
            pixelScale.set(context.viewportScale());
        }
    }

    /**
     * The mode of the next draw: the one of the material, otherwise of the current view, otherwise of the engine.
     */
    public final ERenderColorSpace resolveColorSpace() {
        IView view = Views.current();
        return view.engine().colors().resolve(drawn().getColorSpace(), view.colorSpace());
    }

    /**
     * How this renderer receives the light of the 2D lighting of its view: INHERIT (the default) is lit when it
     * draws with the camera of the lighting; never lit without a lighting, or drawn into another framebuffer.
     */
    public final Renderer setLightReception(ELightReception2D reception) {
        lightReception = Objects.requireNonNull(reception, "reception");
        return this;
    }

    public final ELightReception2D getLightReception() {
        return lightReception;
    }

    // The light mode of the next draw (LightModes), from its reception and the lighting of the current view
    final int resolveLightMode() {
        Lighting2D lighting = Views.current().lighting2D();
        if (lighting == null)
            return LightModes.NONE;

        if (overrides.version() != checkedOverridesVersion)
            checkOverrides();
        return LightAccess.lighting().viewLight(lighting).mode(lightReception, projectionValue, viewValue);
    }

    // What the program of a draw of this mode reads (IViewLight.shaderMode)
    private static int shaderLightMode(int mode) {
        Lighting2D lighting = mode == LightModes.NONE ? null : Views.current().lighting2D();
        return lighting == null ? mode : LightAccess.lighting().viewLight(lighting).shaderMode(mode);
    }

    // INHERIT (the default) takes the mode of the view; LINEAR or GAMMA fixes the mode (of the material: shared)
    public final Renderer setColorSpace(ERenderColorSpace colorSpace) {
        material.setColorSpace(colorSpace);
        return this;
    }

    public final ERenderColorSpace getColorSpace() {
        return material.getColorSpace();
    }

    // Depth test of the material (shared with its other renderers)
    public final Renderer setDepthTest(boolean depthTest) {
        material.setDepthTest(depthTest);
        return this;
    }

    public final boolean isDepthTest() {
        return material.isDepthTest();
    }

    // Depth write of the material (shared with its other renderers)
    public final Renderer setDepthWrite(boolean depthWrite) {
        material.setDepthWrite(depthWrite);
        return this;
    }

    public final boolean isDepthWrite() {
        return material.isDepthWrite();
    }

    // Hook (call super): a subclass may redefine it to return its own type. Culling of the material (shared)
    public Renderer setFaceCulling(boolean faceCulling) {
        material.setFaceCulling(faceCulling);
        return this;
    }

    public final boolean isFaceCulling() {
        return material.isFaceCulling();
    }

    /**
     * Where the draws are seen against the zones of the cutout image of the view (Material.setCutout), in the
     * material (shared): OUTSIDE only outside them, INSIDE only inside them, null (the default) everywhere.
     */
    public final Renderer setCutout(ECutoutSide side) {
        material.setCutout(side);
        return this;
    }

    public final ECutoutSide getCutout() {
        return material.getCutout();
    }

    /** How much the draws glow (Material.setGlow), in the material (shared): 0, the default, for none. */
    public final Renderer setGlow(float glow) {
        material.setGlow(glow);
        return this;
    }

    public final float getGlow() {
        return material.getGlow();
    }

    // How the draws mix with what is already drawn (ALPHA by default), in the material (shared)
    public final Renderer setBlendMode(EBlendMode blendMode) {
        material.setBlendMode(blendMode);
        return this;
    }

    public final EBlendMode getBlendMode() {
        return material.getBlendMode();
    }

    /*
     * Hook called with the program in use, before draw: binds the textures of the material and sends the values.
     * A subclass binds its own textures or sends values computed at each draw here, and calls super
     * (or sendShaderValues).
     */
    public void updateShader(){
        drawn().bindTextures();
        sendShaderValues();
    }

    /**
     * Hook: draws the geometry, with the program in use and the values sent (one or several draw calls). Called by
     * display only: to draw a renderer yourself, call display; called alone, this hook skips the batch, the program,
     * the values and the render state, and nothing visible is drawn.
     */
    public abstract void draw();

    // A value of this renderer (wins over the one of its material); material().addShaderValue for a common one
    @Override
    public final Renderer addShaderValue(String name, Class<?> type, Object object){
        overrides.put(new ShaderValue(name, type, object), false);
        return this;
    }

    // A value of this renderer (not of its material)
    @Override
    public final boolean hasShaderValue(String name) {
        return overrides.has(name);
    }

    // The value of this renderer under this name, null when none (like hasShaderValue; material().getShaderValue
    // for the one of its material)
    public final ShaderValue getShaderValue(String name) {
        return overrides.get(name);
    }

    // Removes a value of this renderer (the one of its material, if any, is sent again)
    @Override
    public final Renderer removeShaderValue(String name) {
        overrides.remove(name);
        return this;
    }

    // Change the object of a value added with addShaderValue on this renderer
    @Override
    public final Renderer updateShaderValue(String name, Object object) {
        ShaderValue value = overrides.get(name);
        if (value == null)
            throw new IllegalArgumentException("No shader value " + name + " in " + getClass().getSimpleName()
                    + ": add it first with addShaderValue(name, type, object)"
                    + (material.hasShaderValue(name) ? " (its material has one: material().updateShaderValue)" : ""));

        value.setObject(object);

        return this;
    }

    // The values of this renderer (not of its material) given to the other one: the same objects, shared
    public final Renderer copyShaderValuesTo(Renderer other, boolean eraseExisting){
        for (ShaderValue value : overrides.values()) {
            if (other.overrides.has(value.getName()) && !eraseExisting)
                continue;

            other.overrides.put(value, overrides.isOptional(value.getName()));
        }

        return other;
    }

    // Send one value to the current program, found by its name (skipped by it when unchanged)
    protected final void sendToShader(ShaderValue value) {
        getShader().sendValueToShader(value);
    }

    /**
     * Hook (call super): a subclass that follows the position redefines it. The argument is only read: it may be a
     * vector reused by the renderer (setX, setY, setZ), so a redefinition copies it and never keeps it.
     */
    public void setPosition(Vector3f position){
        this.position.x = position.x;
        this.position.y = position.y;
        this.position.z = position.z;

        applyModel();
    }

    // Through setPosition: a subclass that follows the position sees these changes too
    public final void setX(float x){
        setPosition(positionArgument.set(x, position.y, position.z));
    }

    public final void setY(float y){
        setPosition(positionArgument.set(position.x, y, position.z));
    }

    public final void setZ(float z){
        setPosition(positionArgument.set(position.x, position.y, z));
    }

    public final void setScale(Vector3f scale){
        this.scale.x = scale.x;
        this.scale.y = scale.y;
        this.scale.z = scale.z;

        applyModel();
    }

    public final void setRotation(float angle, Vector3f rotation){
        this.rotation.x = rotation.x;
        this.rotation.y = rotation.y;
        this.rotation.z = rotation.z;

        this.angle = angle;

        applyModel();
    }


    public final void setRotation(Renderer other){
        this.rotation.x = other.rotation.x;
        this.rotation.y = other.rotation.y;
        this.rotation.z = other.rotation.z;

        this.angle = other.angle;

        applyModel();
    }

    public final void setRotationAngle(float angle){
        this.angle = angle;

        applyModel();
    }

    // Hook (call super): a subclass that follows the rotation redefines it
    public void setRotationZ(float angle){
        this.angle = angle;

        this.rotation.x = 0;
        this.rotation.y = 0;
        this.rotation.z = 1;

        applyModel();
    }

    public final void applyModel(){
        this.model.identity();

        this.model.translate(this.position);
        this.model.rotate(angle, this.rotation);
        this.model.scale(this.scale.x * modelUnit, this.scale.y * modelUnit, this.scale.z);
    }

    public final Renderer setVisible(boolean visible) {
        this.visible = visible;
        return this;
    }

    public final boolean isVisible() {
        return visible;
    }

    public final Renderer toggleVisible() {
        visible = !visible;
        return this;
    }

    // Hook (call super): draws in this color; a subclass also stops its textures there
    public ShaderValue setColorMode(Color4f color) {
        ShaderValue value = new ShaderValue(ShaderUniforms.COLOR, Color4f.class, color);
        overrides.put(value, false);

        return value;
    }

    // Hook (call super): neither color nor texture
    public void setNoColorNoTextureMode() {
        removeShaderValue(ShaderUniforms.COLOR);
    }

    // Hook: the position of the drawn object, a subclass may compute it (an animation with its own reference)
    public Vector3f position(){
        return position;
    }

    public final Vector3f scale() { return scale; }

    public final Vector3f rotationAxis() { return rotation; }

    public final float getRotationAngle() { return angle; }

    public final Matrix4f getModel(){
        return new Matrix4f(model);
    }

    public final void setReferenceCamera(Camera camera){
        if (camera == null)
            return;

        referenceCamera = camera;
        putOptionalValue(ShaderUniforms.PROJECTION, camera.getProjection());
        putOptionalValue(ShaderUniforms.VIEW, camera.getView());
    }

    // Hook called when the renderer is no longer used: a subclass releases what it created, then calls super
    @Override
    public void unload() {
        // Given back once: unload can be called twice
        if (!materialReleased) {
            material.release();
            materialReleased = true;
        }
        setDrawMaterial(null);
    }
}
