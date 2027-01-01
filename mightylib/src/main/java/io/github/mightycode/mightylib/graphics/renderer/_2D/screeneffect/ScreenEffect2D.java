package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.EFrameBufferFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer.internal.FullScreenPass;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * A full screen effect of a chain ({@link ScreenEffects2D}): a shader that reads the image of the view and writes it
 * again, changed, in one pass or several. Its fragment shader includes utils/screenEffect.glsl (screenIn reads the
 * image at texCoords, screenOut writes the result, mlIntensity is the intensity of the effect) and is linked with
 * the vertex shader framebuffers/postProcessingV.glsl. Its values are parameters it declares in its constructor
 * (number, vector, color, lut), each sent to a uniform: the game changes them, the presets of the chain fade them.
 * An effect that needs smaller images on its way (a glow, a cheap wide blur) declares work surfaces (surface) and
 * says where each pass reads and writes (route).
 * An effect is in one chain at a time; it is skipped, at no cost, while it is turned off, while its intensity is 0
 * and while its shader is not loaded. Main thread.
 */
public abstract class ScreenEffect2D {
    private final String name;
    private final String shader;
    /** The name of the parameter every effect has: its intensity, from 0 to 1. */
    public static final String INTENSITY = "intensity";

    private boolean enabled = true;
    // Held on or off by a tweak, whatever the game asks
    private boolean enabledHeld;
    private boolean heldEnabled;
    // Its tweakable values, while it is in a chain
    private ScreenEffectTweaks tweaks;
    private final List<ScreenEffectParameter> parameters = new ArrayList<>();
    private final List<ScreenEffectParameter> readOnly = Collections.unmodifiableList(parameters);
    private final ScreenEffectParameter intensity;
    private final List<ScreenEffectSurface> surfaces = new ArrayList<>();
    private final List<ScreenEffectSurface> readOnlySurfaces = Collections.unmodifiableList(surfaces);
    // The samplers of the images its routes read besides, one per uniform
    private final List<RoutedImage> images = new ArrayList<>();
    private boolean routeReported;
    // Its passes this frame
    private int frameCount;
    // Pixels of the image of the view per virtual pixel this frame
    private int pixelScale = 1;
    // The chain it is in, null when in none
    private ScreenEffectList list;
    // Made at the first frame of the effect in a chain, deleted when it leaves it
    private FullScreenPass pass;

    private final Vector2f texelSize = new Vector2f();
    private final ShaderValue texelSizeValue = new ShaderValue(ShaderUniforms.SCREEN_TEXEL_SIZE, Vector2f.class,
            texelSize);
    private final ShaderValue passValue = new ShaderValue(ShaderUniforms.SCREEN_PASS, Integer.class, 0);
    private final ShaderValue passCountValue = new ShaderValue(ShaderUniforms.SCREEN_PASS_COUNT, Integer.class, 1);
    private final ShaderValue encodedValue = new ShaderValue(ShaderUniforms.SCREEN_ENCODED, Integer.class, 1);
    private final ShaderValue hasGlowValue = new ShaderValue(ShaderUniforms.SCREEN_HAS_GLOW, Integer.class, 0);

    /**
     * name: how the effect is found in its chain ({@link ScreenEffects2D#effect}), unique in it. shader: the name of
     * its program (ShaderData), which may still be loading.
     */
    protected ScreenEffect2D(String name, String shader) {
        this.name = Objects.requireNonNull(name, "name");
        this.shader = Objects.requireNonNull(shader, "shader");
        if (name.isEmpty())
            throw new IllegalArgumentException("The name of a screen effect is not empty");
        intensity = number(INTENSITY, ShaderUniforms.SCREEN_INTENSITY, 1f, 0f, 1f);
    }

    /** The name of the effect in its chain. */
    public final String name() {
        return name;
    }

    /** The name of the program of the effect. */
    public final String shader() {
        return shader;
    }

    /** Turned off, the effect is skipped: the image goes to the next effect unchanged. */
    public final ScreenEffect2D setEnabled(boolean enabled) {
        this.enabled = enabled;
        return this;
    }

    /** False when it is turned off, by the game or by its tweak (the command tweak, group screen_effects). */
    public final boolean isEnabled() {
        return enabledHeld ? heldEnabled : enabled;
    }

    /**
     * How much of the effect is seen, from 0 (skipped) to 1 (the default); clamped. Sent to the shader as
     * mlIntensity, which mixes the image read with its result.
     */
    public final ScreenEffect2D setIntensity(float intensity) {
        this.intensity.setNumber(intensity);
        return this;
    }

    public final float getIntensity() {
        return intensity.getNumber();
    }

    // ---- Parameters ----

    /**
     * Declares a number between two bounds, sent to this uniform (float). Called in the constructor of the effect.
     * @throws IllegalArgumentException when the effect has a parameter of this name already
     */
    protected final ScreenEffectParameter number(String name, String uniform, float value, float min, float max) {
        return declare(new ScreenEffectParameter(name, uniform, value, min, max));
    }

    /**
     * Declares a vector of 2 to 4 numbers, sent to this uniform (vec2, vec3 or vec4). Called in the constructor of
     * the effect.
     * @throws IllegalArgumentException when the effect has a parameter of this name already
     */
    protected final ScreenEffectParameter vector(String name, String uniform, float... value) {
        return declare(new ScreenEffectParameter(name, uniform, EScreenEffectParameter.VECTOR, value));
    }

    /**
     * Declares an sRGB color with its alpha, sent to this uniform (vec4) as given: the shader of an effect that
     * works on linear values decodes it. Called in the constructor of the effect.
     * @throws IllegalArgumentException when the effect has a parameter of this name already
     */
    protected final ScreenEffectParameter color(String name, String uniform, Color4f value) {
        return declare(new ScreenEffectParameter(name, uniform, EScreenEffectParameter.COLOR, value.getR(),
                value.getG(), value.getB(), value.getA()));
    }

    /**
     * Declares a color lookup table ({@link LutStrip}) read on the texture units unit and unit + 1 of the effect
     * (two units a Material takes: Material.setTextureChannel refuses the reserved ones when the effect is first
     * drawn): the samplers uniform and uniform + "From" (the table it fades from, the same one without a
     * fade), the float uniform + "Mix" (0: the table it fades from, 1: its own) and the vec2 uniform + "Sizes"
     * (the size of each); utils/lut.glsl reads them. texture: the table shown first. Called in the constructor of
     * the effect, which asks {@link #tableReady} in its passes().
     * @throws IllegalArgumentException when the effect has a parameter of this name already
     */
    protected final ScreenEffectParameter lut(String name, String uniform, int unit, String texture) {
        return declare(new ScreenEffectParameter(name, uniform, unit, texture));
    }

    private ScreenEffectParameter declare(ScreenEffectParameter parameter) {
        if (parameter(parameter.name()) != null)
            throw new IllegalArgumentException("The effect " + name + " has a parameter " + parameter.name()
                    + " already");
        parameters.add(parameter);
        if (pass != null)
            parameter.attach(pass);
        return parameter;
    }

    /** The parameter of this name, null when the effect has none. */
    public final ScreenEffectParameter parameter(String name) {
        for (int i = 0; i < parameters.size(); ++i) {
            if (parameters.get(i).name().equals(name))
                return parameters.get(i);
        }
        return null;
    }

    /** The parameters of the effect, its intensity first, read only. */
    public final List<ScreenEffectParameter> parameters() {
        return readOnly;
    }

    /**
     * True when the texture of this table of the effect is loaded and holds a table (a texture that is unknown, or
     * no strip, is reported once in the log): an effect returns 0 from passes() until then. Called in passes().
     */
    protected final boolean tableReady(ScreenEffectParameter table) {
        if (table.kind() != EScreenEffectParameter.LUT || !parameters.contains(table))
            throw new IllegalArgumentException(table.name() + " is not a table of the effect " + name);
        return pass != null && table.resolveTable(pass.material());
    }

    // ---- Work surfaces ----

    /**
     * Declares a work surface: this part (above 0, at most 1) of the width and of the height of the view in virtual
     * pixels, rounded up. Called in the constructor of the effect; {@link #route} sends the passes there.
     */
    protected final ScreenEffectSurface surface(float scale) {
        return declareSurface(scale, null);
    }

    /**
     * Declares a work surface as {@link #surface(float)}, in this format instead of the one of the surface of the view:
     * RGBA16F for values above 1.
     */
    protected final ScreenEffectSurface surface(float scale, EFrameBufferFormat format) {
        return declareSurface(scale, Objects.requireNonNull(format, "format"));
    }

    private ScreenEffectSurface declareSurface(float scale, EFrameBufferFormat format) {
        ScreenEffectSurface surface = new ScreenEffectSurface(this, scale, format);
        surfaces.add(surface);
        return surface;
    }

    /** The work surfaces of the effect in the order it declared them, read only. */
    public final List<ScreenEffectSurface> surfaces() {
        return readOnlySurfaces;
    }

    /**
     * Pixels of the image of the view per virtual pixel, along each side: 1, or more when the surface of the view is as
     * fine as its window (ESurfaceResolution.WINDOW). Known from the passes() hook on, 1 before the first frame of the
     * effect in a chain. The work surfaces have one pixel per virtual pixel whatever it is.
     */
    protected final int pixelScale() {
        return pixelScale;
    }

    /** The chain the effect is in, null when in none. */
    public final ScreenEffects2D chain() {
        return list == null ? null : list.owner();
    }

    // ---- Hooks ----

    /**
     * Hook called once per frame before the effect is drawn: the number of passes of its shader this frame, each
     * reading the result of the previous one (mlPass: its index, mlPassCount: this number). 0: skipped this frame. The base returns 1.
     */
    protected int passes() {
        return 1;
    }

    /**
     * Hook: true when the shader works on linear values (a blur), false (the base) on sRGB encoded colors, as an
     * image editor shows them (a color grading, a veil). screenIn and screenOut of utils/screenEffect.glsl convert.
     */
    protected boolean linear() {
        return false;
    }

    /**
     * Hook: true when the effect reads what the draws of the view gave as glowing (Material.setGlow), by {@link
     * ScreenEffectRoute#addGlow}. Without such an effect in the chain, the glow of the draws is not written at all. The
     * base returns false.
     */
    protected boolean readsGlow() {
        return false;
    }

    /** True when a draw of the view glows this frame (Material.setGlow), for an effect that reads it: asked in passes(). */
    protected final boolean hasGlow() {
        return list != null && list.owner() != null && list.owner().hasGlow();
    }

    /**
     * Hook called for each pass of the frame (pass: its index, from 0), after passes() and before any is drawn: where
     * it reads and writes. The base leaves the route as given: each pass reads the result of the previous one and
     * writes the image of the chain. An effect that routes a pass writes into its work surfaces but for its last one.
     */
    protected void route(int pass, ScreenEffectRoute route) {
    }

    /**
     * Hook called before each pass of the effect is drawn (pass: its index, from 0): the values of the pass are set
     * here. The base does nothing.
     */
    protected void prepare(int pass) {
    }

    /**
     * Hook called at each tick of the view while the effect is in a chain, turned on or not: seconds moved by the
     * clock of the chain (0 while it is paused). What moves in time (a flash that fades) moves here, never when
     * drawing. The base does nothing.
     */
    protected void update(float seconds) {
    }

    // ---- Chain ----

    ScreenEffectList list() {
        return list;
    }

    void setList(ScreenEffectList list) {
        this.list = list;
    }

    void tick(float seconds) {
        update(seconds);
        if (tweaks != null)
            tweaks.sync();
    }

    boolean isGivenEnabled() {
        return enabled;
    }

    void holdEnabled(boolean held, boolean value) {
        enabledHeld = held;
        heldEnabled = value;
    }

    // In a chain: its values listed by the command tweak
    void openTweaks() {
        if (tweaks != null)
            return;
        tweaks = new ScreenEffectTweaks(this);
        // A value kept by the file of the changes holds from the first frame
        tweaks.sync();
    }

    void closeTweaks() {
        if (tweaks != null)
            tweaks.close();
        tweaks = null;
    }

    // False when turned off or without intensity: nothing of it is made or asked
    boolean wanted() {
        return isEnabled() && intensity.getNumber() > 0f;
    }

    // The passes to draw this frame (its hook), asked once it is ready
    int wantedPasses() {
        frameCount = Math.max(0, passes());
        return frameCount;
    }

    // The size of its work surfaces, in virtual pixels, and the scale of the image, known in its passes() hook
    void follow(int width, int height, int pixelScale) {
        this.pixelScale = pixelScale;
        for (int i = 0; i < surfaces.size(); ++i)
            surfaces.get(i).size(width, height);
    }

    // True when a table of the effect is read on this texture unit
    boolean hasTableOn(int unit) {
        for (int i = 0; i < parameters.size(); ++i) {
            if (parameters.get(i).isTableOn(unit))
                return true;
        }
        return false;
    }

    // The work surfaces on the card
    int surfaceCount() {
        int created = 0;
        for (int i = 0; i < surfaces.size(); ++i) {
            if (surfaces.get(i).isCreated())
                ++created;
        }
        return created;
    }

    // Its passes can't be drawn: skipped, reported once
    void reportRoute(int pass, String refusal) {
        if (routeReported)
            return;
        routeReported = true;
        Logger.Error(Logger.CATEGORY_GL, "The screen effect " + name + " is skipped, the route of its pass " + pass
                + " is refused: " + refusal + " (reported once)");
    }

    // True when its program is the one that would be drawn (the fallback program would hide the image)
    boolean ready() {
        if (pass == null) {
            pass = new FullScreenPass(shader);
            // Linear values are read from the image and written to it: the card decodes and encodes
            pass.setColorSpace(ERenderColorSpace.LINEAR);
            pass.setBlendMode(EBlendMode.NONE);
            pass.optional(texelSizeValue).optional(passValue).optional(passCountValue)
                    .optional(encodedValue).optional(hasGlowValue);
            for (int i = 0; i < parameters.size(); ++i)
                parameters.get(i).attach(pass);
        }
        return pass.material().isShaderLoaded();
    }

    // One pass, into the target bound: the whole image read from the source (ready() returned true). input: the image
    // given to the effect, which the route may read besides. sourceScale: the pixels of the source per virtual pixel.
    // glow: what glows, read when something does
    void draw(int index, FrameBuffer source, int sourceScale, FrameBuffer input, IRenderTextureBindable glow,
              ScreenEffectRoute route) {
        for (int i = 0; i < parameters.size(); ++i)
            parameters.get(i).send();
        texelSize.set((float) sourceScale / source.getWidth(), (float) sourceScale / source.getHeight());
        passValue.setObject(index);
        passCountValue.setObject(frameCount);
        encodedValue.setObject(linear() ? 0 : 1);
        hasGlowValue.setObject(hasGlow() ? 1 : 0);
        prepare(index);
        pass.setBlendMode(route.blendMode());
        pass.material().setMainTexture(source);
        bindImages(source, input, glow, route);
        pass.display();
    }

    private void bindImages(FrameBuffer source, FrameBuffer input, IRenderTextureBindable glow,
                            ScreenEffectRoute route) {
        for (int i = 0; i < route.images(); ++i) {
            RoutedImage image = image(route.uniform(i));
            if (image.unit != route.unit(i)) {
                image.unit = route.unit(i);
                image.value.setObject(image.unit);
            }
            ScreenEffectSurface surface = route.image(i);
            // Without a glow this frame, its unit holds the image given: never read (mlHasGlow)
            IRenderTextureBindable read = route.isGlow(i) && hasGlow() ? glow
                    : surface == null ? input : surface.buffer();
            pass.material().setTextureChannel(read, image.unit);
        }
        // A unit of another pass holds the image read: a texture left there could be the target of this pass, and
        // reading a target is undefined even when the shader does not use what it reads
        for (int i = 0; i < images.size(); ++i) {
            if (!route.usesUnit(images.get(i).unit))
                pass.material().setTextureChannel(source, images.get(i).unit);
        }
    }

    private RoutedImage image(String uniform) {
        for (int i = 0; i < images.size(); ++i) {
            if (images.get(i).value.getName().equals(uniform))
                return images.get(i);
        }
        RoutedImage image = new RoutedImage(uniform);
        images.add(image);
        pass.optional(image.value);
        return image;
    }

    // A sampler of the shader and the unit it reads
    private static final class RoutedImage {
        final ShaderValue value;
        int unit;

        RoutedImage(String uniform) {
            value = new ShaderValue(uniform, Integer.class, 0);
        }
    }

    // Out of its chain, or its chain released
    void releasePass() {
        if (pass != null) {
            pass.unload();
            pass = null;
            for (int i = 0; i < parameters.size(); ++i)
                parameters.get(i).detach();
        }
        images.clear();
        for (int i = 0; i < surfaces.size(); ++i)
            surfaces.get(i).release();
    }
}
