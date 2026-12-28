package io.github.mightycode.mightylib.graphics.renderer;

import io.github.mightycode.mightylib.graphics.GLElement;
import io.github.mightycode.mightylib.graphics.GLResources;
import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.internal.LiveObjects;
import io.github.mightycode.mightylib.graphics.internal.RefCount;
import io.github.mightycode.mightylib.graphics.internal.SharedObjects;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal.CutoutModes;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchStateTable;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.Batches2D;
import io.github.mightycode.mightylib.graphics.renderer.internal.RendererAccess;
import io.github.mightycode.mightylib.graphics.renderer.internal.TextureUnits;
import io.github.mightycode.mightylib.graphics.shader.Shader;
import io.github.mightycode.mightylib.graphics.shader.ShaderData;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.Texture;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * How things are drawn, shared by the renderers that draw them alike: the program (its fallback when it failed;
 * nothing is drawn while the program or the main texture loads), the values of uniforms common to its renderers, the
 * textures (main texture on unit 0, channels on units 1 to MAX_TEXTURE_CHANNELS) and the OpenGL state (RenderState:
 * depth, culling, blend, color space).
 * <p>
 * A renderer created with a shader name has a material of its own. The material of a renderer is shared only
 * explicitly (Renderer.setMaterial, a constructor that takes a Material): changing a shared material changes all its
 * renderers, there is never an implicit copy. What differs between its renderers stays in each renderer (transform,
 * color, visibility, camera, and its own values, which win over those of the material).
 * <p>
 * Each renderer that draws it retains it, and releases it when unloaded; the last release frees it (the program and
 * the textures given back). A material created by the game starts without reference: the game retains it itself to
 * keep it after its renderers. Main thread only.
 */
@API(status = EXPERIMENTAL)
public final class Material implements IUniformTarget {
    // Texture units 1 to MAX_TEXTURE_CHANNELS of setTextureChannel (unit 0 is the main texture)
    public static final int MAX_TEXTURE_CHANNELS = 30;

    // Belong to the engine of the view that creates the material
    private final GLResources glResources = Views.engine().glResources();
    private final Resources resources = Views.engine().resources();

    // Program of the shader, held (urgent reference) until the material is freed
    private final Shader shader;
    // False when the name asked is unknown: shader is the program of the fallback data
    private final boolean shaderKnown;
    private final boolean in2D;
    // Drawn with when shader failed, cached at the first use (see getShader)
    private Shader fallbackShader;
    private ShaderSink sink;
    private ShaderSink fallbackSink;

    private final UniformValues values = new UniformValues();
    private IRenderTextureBindable mainTexture;
    private IRenderTextureBindable[] textures;
    private final RenderState renderState;

    private final LiveObjects<Material> liveMaterials = SharedObjects.of(glResources).materials();

    private final RefCount references = new RefCount("Material", () -> {
        liveMaterials.unregister(this);
        free();
    });
    private int version;
    // The side of the zones of the cutout image of the view where its draws are seen, null: never cut
    private ECutoutSide cutout;
    private static final Float NO_GLOW = 0f;
    // Boxed once: sent at each draw
    private Float glow = NO_GLOW;

    // Names the 2D batch gives itself to the batch program (not taken from the values of the material)
    private static final UniformValues BATCH_VALUES = new UniformValues();

    static {
        for (String name : Renderer.BATCH_HANDLED_VALUES)
            BATCH_VALUES.put(new ShaderValue(name, Integer.class, 0), true);
    }

    // The batch equivalents of the shader (taken with it: the references of a material do not wait for its first
    // batched draw, which a renderer out of view or an empty text delays) and the part of the material in the 2D
    // batches, valid for this table, generation, version and program
    private Shader batchShader;
    private ShaderSink batchSink;
    // Its instanced equivalent ("batchInstanced"), null when none
    private Shader batchInstancedShader;
    private ShaderSink batchInstancedSink;
    // The formats they read (registry.shaders().batchFormat)
    private BatchFormat batchFormat;
    private BatchFormat batchInstancedFormat;
    private BatchStateTable batchTable;
    private int batchGeneration;
    private int batchVersion;
    private long batchProgramStamp;
    // The program of the batch shader the part was built with (a new link checks its format again)
    private long batchLinkStamp;
    private int batchPartId = -1;
    private boolean batchReadsColor;
    private boolean batchReadsFlash;

    /**
     * Takes the program of the shader (the fallback one when it failed or is unknown); the tag of the shader
     * chooses the default depth state (2D: neither test nor write).
     */
    public Material(String shaderName) {
        // Unknown or failed: the fallback data, whose program is linked from the start
        ShaderData shaderData = resources.getResourceOrFallback(ShaderData.class, shaderName);
        shader = (Shader) glResources.acquire(shaderData, true);
        shaderKnown = shaderName.equals(shaderData.getDataName());
        in2D = shaderData.isDimension2DShader();
        acquireBatchShaders();

        renderState = new RenderState(!in2D, !in2D, false);
        liveMaterials.register(this);
    }

    // ---- Program ----

    // The version of the material found drawable with everything loaded: what it holds stays loaded, one int read
    private int drawableVersion = -1;

    /**
     * False while the program or the main texture is on its way: its draws are then skipped (what loads is not drawn).
     * True when one failed: its fallback shows it. A channel does not count: a pass over the whole screen that waits
     * for a table is still drawn.
     */
    boolean isDrawable() {
        if (drawableVersion == version)
            return true;
        if (shader.isPending())
            return false;

        boolean loaded = shader.isLoaded();
        if (mainTexture instanceof GLElement) {
            if (((GLElement) mainTexture).isPending())
                return false;
            loaded &= ((GLElement) mainTexture).isLoaded();
        }
        if (loaded)
            drawableVersion = version;
        return true;
    }

    /** The program if linked, otherwise the fallback one (failed, or still loading and then not drawn), always linked. */
    public Shader getShader() {
        if (shader.isLoaded())
            return shader;

        // Fixed once the fallback data are loaded: no lookup at each draw
        if (fallbackShader == null)
            fallbackShader = (Shader) glResources.fallback(ShaderData.class);
        return fallbackShader;
    }

    /**
     * True when the program of the shader asked is the one drawn: false while it loads (nothing is drawn), when it
     * failed or when its name is unknown (the fallback program is drawn instead).
     */
    public boolean isShaderLoaded() {
        return shaderKnown && shader.isLoaded();
    }

    /** The tag of the shader: 2D (camera 2D, no depth by default) or 3D. */
    public boolean isDimension2D() {
        return in2D;
    }

    // The current program as the target of the values (the same object for a program: its locations are kept)
    IUniformSink sink() {
        Shader current = getShader();
        if (current == shader) {
            if (sink == null)
                sink = new ShaderSink(shader);
            return sink;
        }

        if (fallbackSink == null || fallbackSink.shader != current)
            fallbackSink = new ShaderSink(current);
        return fallbackSink;
    }

    // ---- Values ----

    @Override
    public Material addShaderValue(String name, Class<?> type, Object object) {
        values.put(new ShaderValue(name, type, object), false);
        changed();
        return this;
    }

    /** A value sent only when the program has its uniform (never reported missing). */
    public Material putOptionalValue(ShaderValue value) {
        values.put(value, true);
        changed();
        return this;
    }

    @Override
    public Material updateShaderValue(String name, Object object) {
        ShaderValue value = values.get(name);
        if (value == null)
            throw new IllegalArgumentException("No shader value " + name + " in the material: add it first with "
                    + "addShaderValue(name, type, object)");

        value.setObject(object);
        changed();
        return this;
    }

    @Override
    public Material removeShaderValue(String name) {
        if (values.remove(name))
            changed();
        return this;
    }

    @Override
    public boolean hasShaderValue(String name) {
        return values.has(name);
    }

    /** The value of this name, null when there is none. */
    public ShaderValue getShaderValue(String name) {
        return values.get(name);
    }

    // Sends the values of the material to its current program, but those that the renderer gives itself
    void sendValues(UniformValues overrides) {
        values.send(sink(), overrides);
    }

    // ---- Textures ----

    /**
     * The shared texture of the TextureData of this name, on unit 0 (an unknown name gives the fallback texture).
     */
    public Material setMainTexture(String name) {
        return setMainTexture(acquireTexture(name));
    }

    /**
     * The texture on unit 0. A GL element given here is referenced by the material: released when replaced or when
     * the material is freed.
     */
    public Material setMainTexture(IRenderTextureBindable texture) {
        if (mainTexture == texture) {
            // Already held: the new reference is not needed
            if (texture instanceof GLElement)
                glResources.releaseResource((GLElement) texture);
            return this;
        }

        releaseTexture(mainTexture);
        mainTexture = texture;
        changed();
        return this;
    }

    /** The texture on unit 0, null when none. */
    public IRenderTextureBindable getMainTexture() {
        return mainTexture;
    }

    /**
     * The shared texture of this name on the unit (1 to MAX_TEXTURE_CHANNELS, except {@link DrawBatch2D#TABLE_UNIT} and
     * {@link Lighting2D#IMAGE_UNIT}, the light image of the 2D lighting).
     * @throws IllegalArgumentException if unit is out of range or a unit of the 2D batch
     */
    public Material setTextureChannel(String name, int unit) {
        checkTextureChannel(unit);
        return setTextureChannel(acquireTexture(name), unit);
    }

    /**
     * The texture on the unit (1 to MAX_TEXTURE_CHANNELS, except {@link DrawBatch2D#TABLE_UNIT} and
     * {@link Lighting2D#IMAGE_UNIT}, the light image of the 2D lighting), the one already there released (when a GL
     * element).
     * @throws IllegalArgumentException if unit is out of range or a unit of the 2D batch
     */
    public Material setTextureChannel(IRenderTextureBindable texture, int unit) {
        checkTextureChannel(unit);

        if (textures == null)
            textures = new IRenderTextureBindable[MAX_TEXTURE_CHANNELS];
        else if (textures[unit - 1] == texture) {
            if (texture instanceof GLElement)
                glResources.releaseResource((GLElement) texture);
            return this;
        } else
            releaseTexture(textures[unit - 1]);

        textures[unit - 1] = texture;
        changed();
        return this;
    }

    /** The texture on the unit (1 to MAX_TEXTURE_CHANNELS), null when none. */
    public IRenderTextureBindable getTextureChannel(int unit) {
        checkTextureChannel(unit);
        return textures == null ? null : textures[unit - 1];
    }

    static void checkTextureChannel(int unit) {
        String refusal = TextureUnits.Refusal(unit);
        if (refusal != null)
            throw new IllegalArgumentException(refusal);
    }

    // Binds the textures to their units (before the draw)
    void bindTextures() {
        if (mainTexture != null)
            mainTexture.bindRenderTexture(0);

        if (textures != null) {
            for (int i = 0; i < textures.length; ++i) {
                if (textures[i] != null)
                    textures[i].bindRenderTexture(i + 1);
            }
        }
    }

    private Texture acquireTexture(String name) {
        return (Texture) glResources.acquire(resources.getResourceOrFallback(TextureData.class, name), true);
    }

    private void releaseTexture(IRenderTextureBindable texture) {
        if (texture instanceof GLElement)
            glResources.releaseResource((GLElement) texture);
    }

    // ---- State ----

    // Applied before each draw of its renderers
    RenderState renderState() {
        return renderState;
    }

    public Material setDepthTest(boolean depthTest) {
        renderState.setDepthTest(depthTest);
        changed();
        return this;
    }

    public boolean isDepthTest() {
        return renderState.isDepthTest();
    }

    public Material setDepthWrite(boolean depthWrite) {
        renderState.setDepthWrite(depthWrite);
        changed();
        return this;
    }

    public boolean isDepthWrite() {
        return renderState.isDepthWrite();
    }

    public Material setFaceCulling(boolean faceCulling) {
        renderState.setFaceCulling(faceCulling);
        changed();
        return this;
    }

    public boolean isFaceCulling() {
        return renderState.isFaceCulling();
    }

    public Material setBlendMode(EBlendMode blendMode) {
        renderState.setBlendMode(blendMode);
        changed();
        return this;
    }

    public EBlendMode getBlendMode() {
        return renderState.getBlendMode();
    }

    /**
     * Where the draws of this material are seen against the zones of the cutout image of their view
     * (Scene.enableCutout2D): {@link ECutoutSide#OUTSIDE} only outside them (a hollow wall),
     * {@link ECutoutSide#INSIDE} only inside them (a bridge), {@code null} (the default) everywhere. Read by the 2D
     * shaders of the engine (utils/cutout2D.glsl); never cut without a cutout image, or into another target than the
     * surface of the view.
     */
    public Material setCutout(ECutoutSide side) {
        if (side != cutout) {
            cutout = side;
            changed();
        }
        return this;
    }

    public ECutoutSide getCutout() {
        return cutout;
    }

    /**
     * How much the draws of this material glow, whatever their shape: their own color, before the light of the scene,
     * multiplied by this value, is given to the effects of the view that read it (BloomEffect2D makes a halo of it). 0
     * (the default): they do not glow by themselves, and hide the glow of what is under them; 1 for the color as it
     * is, above for a small or strong source. Read by the 2D shaders of the engine and those that call lit2D of
     * utils/light2D.glsl, for the draws into the surface of a view; costs nothing in a view where nothing glows. With
     * the blend mode MULTIPLY, never.
     */
    public Material setGlow(float glow) {
        if (!(glow >= 0f) || Float.isInfinite(glow))
            throw new IllegalArgumentException("The glow of a material is 0 or more: " + glow);
        if (glow != this.glow) {
            this.glow = glow;
            changed();
        }
        return this;
    }

    public float getGlow() {
        return glow;
    }

    Float glowValue() {
        return glow;
    }

    // INHERIT (the default) takes the mode of the view; LINEAR or GAMMA fixes the mode of the material
    public Material setColorSpace(ERenderColorSpace colorSpace) {
        renderState.setColorSpace(colorSpace);
        changed();
        return this;
    }

    public ERenderColorSpace getColorSpace() {
        return renderState.getColorSpace();
    }

    // ---- Sharing ----

    /** One more user of this material (a renderer that draws with it, or the game to keep it). */
    public void retain() {
        references.retain();
    }

    /**
     * A user is done with this material: the last one frees it (program and textures given back).
     * @return true when this release freed the material
     * @throws IllegalStateException when released more times than retained
     */
    public boolean release() {
        return references.release();
    }

    /** Number of users that retained this material and did not release it. */
    public int references() {
        return references.references();
    }

    public boolean isFreed() {
        return references.isFreed();
    }

    private void free() {
        glResources.releaseResource(shader);
        if (batchShader != null) {
            glResources.releaseResource(batchShader);
            batchShader = null;
            batchSink = null;
        }
        if (batchInstancedShader != null) {
            glResources.releaseResource(batchInstancedShader);
            batchInstancedShader = null;
            batchInstancedSink = null;
        }
        batchTable = null;
        releaseTexture(mainTexture);
        mainTexture = null;
        if (textures != null) {
            for (int i = 0; i < textures.length; ++i) {
                releaseTexture(textures[i]);
                textures[i] = null;
            }
        }
    }

    // ---- Sorting ----

    private void changed() {
        ++version;
    }

    /**
     * Incremented by each change made through the material (value added, changed or removed, texture, state): what
     * depends on its content (a batch) is built again when it changes. An object of a value changed in place by
     * the game is not seen.
     */
    public int version() {
        return version;
    }

    /**
     * The part of the material in the sort key of the draws: equal for two materials in the same state, so that their
     * draws follow each other. Bits, high to low: current program id (10), hash of the textures and their units (14),
     * blend mode (3), depth test and write (2), culling (1). A hint for sorting: two different states may collide.
     */
    public int sortKeyPart() {
        int program = getShader().getShaderId() & 0x3FF;
        int texturesHash = texturesHash() & 0x3FFF;
        int blend = renderState.getBlendMode().ordinal() & 0x7;
        int depth = (renderState.isDepthTest() ? 2 : 0) | (renderState.isDepthWrite() ? 1 : 0);
        int culling = renderState.isFaceCulling() ? 1 : 0;

        return program << 20 | texturesHash << 6 | blend << 3 | depth << 1 | culling;
    }

    private int texturesHash() {
        int hash = mainTexture == null ? 0 : System.identityHashCode(mainTexture);
        if (textures != null) {
            for (int i = 0; i < textures.length; ++i) {
                if (textures[i] != null)
                    hash = 31 * hash + (i + 1) * System.identityHashCode(textures[i]);
            }
        }

        // Folds the high bits into the kept ones
        return hash ^ (hash >>> 14) ^ (hash >>> 28);
    }

    // ---- 2D batches ----

    // The 2D batch reaches its part through RendererAccess
    static {
        RendererAccess.setMaterial(Material::batchPart);
    }

    /**
     * The id of the part of this material in the 2D batches of the table (its batch program, textures, state and
     * values), -1 when its draws can't be batched now: its program or main texture is not loaded, its shader has no
     * batch equivalent ("batch" in shaders.json), or the batch program is not loaded yet. Built again when the version,
     * the program or the table generation changes, otherwise an int read (asked at each batched draw). Main thread.
     */
    int batchPart(BatchStateTable table) {
        if (!shader.isLoaded() || !isDrawable())
            return -1;
        if (batchShader == null || !batchShader.isLoaded())
            return -1;
        // The part is the one built for these programs: their format was checked then
        if (table == batchTable && table.partsGeneration() == batchGeneration && version == batchVersion
                && shader.programStamp() == batchProgramStamp && batchShader.programStamp() == batchLinkStamp)
            return batchPartId;

        Batches2D batches = Batches2D.of(glResources);
        if (!batches.readsFormat(batchShader, batchFormat))
            return -1;

        boolean readsTextures = shader.samplesTextures();
        batchReadsColor = shader.location(ShaderUniforms.COLOR) != -1;
        batchReadsFlash = shader.location(ShaderUniforms.FLASH) != -1;
        IRenderTextureBindable unit0 = readsTextures && mainTexture != null ? mainTexture : batches.whiteTexture();
        IRenderTextureBindable[] channels = readsTextures && textures != null ? textures.clone() : null;
        // The largest margin of view culling of its shader and of its batch programs
        float cullMargin = Math.max(CullMargin(shader), Math.max(CullMargin(batchShader),
                batchInstancedShader == null ? 0f : CullMargin(batchInstancedShader)));
        MaterialBatchPart part = new MaterialBatchPart(batches, batchShader, batchFormat, batchInstancedShader,
                batchInstancedFormat, unit0, channels, renderState, values.size() > 0 ? this : null, cullMargin,
                CutoutModes.Of(cutout), glow);

        batchPartId = table.materialPart(part);
        batchTable = table;
        batchGeneration = table.partsGeneration();
        batchVersion = version;
        batchProgramStamp = shader.programStamp();
        batchLinkStamp = batchShader.programStamp();
        return batchPartId;
    }

    // "cullMargin" of the entry of the shader, 0 when invalid (the shader then failed: its fallback has none)
    private static float CullMargin(Shader program) {
        float margin = program.getData().getCullMargin();
        return margin >= 0f ? margin : 0f;
    }

    // The batch equivalents of the shader, held until the material is freed (null when it has none)
    private void acquireBatchShaders() {
        String name = shader.getData().getDataName();
        String batchName = Views.engine().shaders().batchShader(name);
        if (batchName == null)
            return;

        batchShader = (Shader) glResources.acquire(resources.getResourceOrFallback(ShaderData.class, batchName), true);
        batchSink = new ShaderSink(batchShader);
        batchFormat = Views.engine().shaders().batchFormat(batchName);

        String instancedName = Views.engine().shaders().batchInstancedShader(name);
        if (instancedName != null) {
            batchInstancedFormat = Views.engine().shaders().batchFormat(instancedName);
            batchInstancedShader = (Shader) glResources.acquire(
                    resources.getResourceOrFallback(ShaderData.class, instancedName), true);
            batchInstancedSink = new ShaderSink(batchInstancedShader);
        }
    }

    // The program of the material has the uniform color: its batched draws take the color of the renderer
    boolean batchReadsColor() {
        return batchReadsColor;
    }

    // The program of the material has the uniform of the flash: its batched draws take the flash of the renderer
    boolean batchReadsFlash() {
        return batchReadsFlash;
    }

    // The common values to the batch program, but those the batch gives itself (camera, color, color mode)
    void sendBatchValues(boolean instanced) {
        values.send(instanced ? batchInstancedSink : batchSink, BATCH_VALUES);
    }

    // The values of the material sent to a program
    private static final class ShaderSink implements IUniformSink {
        private final Shader shader;

        ShaderSink(Shader shader) {
            this.shader = shader;
        }

        @Override
        public long programStamp() {
            return shader.programStamp();
        }

        @Override
        public int location(String name) {
            return shader.location(name);
        }

        @Override
        public void send(int location, ShaderValue value) {
            shader.sendValue(location, value);
        }

        @Override
        public void reportMissing(String name) {
            shader.reportMissingUniform(name);
        }
    }
}
