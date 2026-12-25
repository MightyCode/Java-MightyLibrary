package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer.internal.FullScreenPass;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import org.joml.Vector2f;

import java.util.Objects;

/**
 * A full screen effect of a chain ({@link ScreenEffects2D}): a shader that reads the image of the view and writes it
 * again, changed, in one pass or several. Its fragment shader includes utils/screenEffect.glsl (screenIn reads the
 * image at texCoords, screenOut writes the result, mlIntensity is the intensity of the effect) and is linked with
 * the vertex shader framebuffers/postProcessingV.glsl. An effect is in one chain at a time; it is skipped, at no
 * cost, while it is turned off, while its intensity is 0 and while its shader is not loaded. Main thread.
 */
public abstract class ScreenEffect2D {
    private final String name;
    private final String shader;
    private boolean enabled = true;
    private float intensity = 1f;
    // The chain it is in, null when in none
    private ScreenEffectList list;
    // Made at the first frame of the effect in a chain, deleted when it leaves it
    private FullScreenPass pass;

    private final ShaderValue intensityValue = new ShaderValue(ShaderUniforms.SCREEN_INTENSITY, Float.class, 1f);
    private float sentIntensity = 1f;
    private final Vector2f texelSize = new Vector2f();
    private final ShaderValue texelSizeValue = new ShaderValue(ShaderUniforms.SCREEN_TEXEL_SIZE, Vector2f.class,
            texelSize);
    private final ShaderValue passValue = new ShaderValue(ShaderUniforms.SCREEN_PASS, Integer.class, 0);
    private final ShaderValue encodedValue = new ShaderValue(ShaderUniforms.SCREEN_ENCODED, Integer.class, 1);

    /**
     * name: how the effect is found in its chain ({@link ScreenEffects2D#effect}), unique in it. shader: the name of
     * its program (ShaderData), which may still be loading.
     */
    protected ScreenEffect2D(String name, String shader) {
        this.name = Objects.requireNonNull(name, "name");
        this.shader = Objects.requireNonNull(shader, "shader");
        if (name.isEmpty())
            throw new IllegalArgumentException("The name of a screen effect is not empty");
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

    public final boolean isEnabled() {
        return enabled;
    }

    /**
     * How much of the effect is seen, from 0 (skipped) to 1 (the default); clamped. Sent to the shader as
     * mlIntensity, which mixes the image read with its result.
     */
    public final ScreenEffect2D setIntensity(float intensity) {
        this.intensity = Float.isNaN(intensity) ? 0f : Math.max(0f, Math.min(1f, intensity));
        return this;
    }

    public final float getIntensity() {
        return intensity;
    }

    /** The chain the effect is in, null when in none. */
    public final ScreenEffects2D chain() {
        return list == null ? null : list.owner();
    }

    // ---- Hooks ----

    /**
     * Hook called once per frame before the effect is drawn: the number of passes of its shader this frame, each
     * reading the result of the previous one (mlPass: its index). 0: skipped this frame. The base returns 1.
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
    }

    // The passes to draw this frame: 0 when turned off, without intensity, or when its hook says so
    int wantedPasses() {
        if (!enabled || intensity <= 0f)
            return 0;
        return Math.max(0, passes());
    }

    // True when its program is the one that would be drawn (the fallback program would hide the image)
    boolean ready() {
        if (pass == null) {
            pass = new FullScreenPass(shader);
            // Linear values are read from the image and written to it: the card decodes and encodes
            pass.setColorSpace(ERenderColorSpace.LINEAR);
            pass.setBlendMode(EBlendMode.NONE);
            pass.optional(intensityValue).optional(texelSizeValue).optional(passValue).optional(encodedValue);
        }
        return pass.material().isShaderLoaded();
    }

    // One pass, into the target bound: the whole image read from the source (ready() returned true)
    void draw(int index, FrameBuffer source) {
        if (intensity != sentIntensity) {
            sentIntensity = intensity;
            intensityValue.setObject(intensity);
        }
        texelSize.set(1f / source.getWidth(), 1f / source.getHeight());
        passValue.setObject(index);
        encodedValue.setObject(linear() ? 0 : 1);
        prepare(index);
        pass.material().setMainTexture(source);
        pass.display();
    }

    // Out of its chain, or its chain released
    void releasePass() {
        if (pass != null) {
            pass.unload();
            pass = null;
        }
    }
}
