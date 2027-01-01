package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.internal.TextureUnits;

import java.util.Arrays;
import java.util.Objects;

/**
 * Where a pass of a full screen effect reads and writes, filled by the effect at each frame
 * ({@link ScreenEffect2D#route}). Left as given, the pass reads the result of the previous one (the image given to
 * the effect for its first pass) and writes the image of the chain. An effect that routes a pass writes the image of
 * the chain in its last pass alone, without mixing, and each earlier pass into a work surface: the image given to it
 * can be read until then. No pass reads the surface it writes. On a surface as fine as its window
 * (ESurfaceResolution.WINDOW), a pass that writes into a work surface reads the image given to the effect and the glow
 * of the view reduced to one pixel per virtual pixel, as on a surface of the virtual size, unless it asks for the fine
 * ones ({@link #readFine}); the pass that writes the image of the chain reads the fine ones. A route that breaks these
 * rules is an error in the log, once, and the effect is skipped. Kept by the chain: not to be held after the hook.
 */
public final class ScreenEffectRoute {
    // The image read: a work surface, or null with readsInput (the image given to the effect) or without (the default)
    private ScreenEffectSurface source;
    private boolean readsInput;
    // The surface written, null for the image of the chain
    private ScreenEffectSurface target;
    private EBlendMode blendMode = EBlendMode.NONE;
    private boolean routed;
    private boolean fine;

    // The images read besides: the sampler, its unit and the surface (null: the image given to the effect)
    private String[] uniforms = new String[2];
    private int[] units = new int[2];
    private ScreenEffectSurface[] images = new ScreenEffectSurface[2];
    // The image is the glow of the view (its surface is then null)
    private boolean[] glows = new boolean[2];
    private int imageCount;

    ScreenEffectRoute() {}

    /** The pass reads the image given to the effect. */
    public ScreenEffectRoute readInput() {
        source = null;
        readsInput = true;
        routed = true;
        return this;
    }

    /** The pass reads this work surface of the effect. */
    public ScreenEffectRoute read(ScreenEffectSurface surface) {
        source = Objects.requireNonNull(surface, "surface");
        readsInput = false;
        routed = true;
        return this;
    }

    /**
     * The pass reads the image given to the effect and the glow of the view with all their pixels, even when it writes
     * into a work surface: for a shader that must see each of them (a threshold) and that reduces them itself, a virtual
     * pixel holding {@link ScreenEffect2D#pixelScale} of them along each side (mlTexelSize is the size of a virtual
     * pixel, screenPixel() of utils/screenEffect.glsl the size of one of them). Changes nothing where the surface of the
     * view has the virtual size.
     */
    public ScreenEffectRoute readFine() {
        fine = true;
        return this;
    }

    /** The pass writes into this work surface of the effect, over its whole size. */
    public ScreenEffectRoute write(ScreenEffectSurface surface) {
        target = Objects.requireNonNull(surface, "surface");
        routed = true;
        return this;
    }

    /**
     * How the pass mixes with what its work surface holds (from an earlier pass, or from the frame before): NONE, the
     * default, replaces it. The image of the chain is always replaced.
     */
    public ScreenEffectRoute setBlendMode(EBlendMode blendMode) {
        this.blendMode = Objects.requireNonNull(blendMode, "blendMode");
        routed = true;
        return this;
    }

    /**
     * The pass reads the image given to the effect besides the one it reads: a sampler of its shader (screenAt of
     * utils/screenEffect.glsl reads it) on this texture unit, one a Material takes (Material.setTextureChannel)
     * that neither another image of the pass nor a table of the effect uses.
     */
    public ScreenEffectRoute addInput(String uniform, int unit) {
        return add(uniform, unit, null, false);
    }

    /**
     * The pass reads this work surface of the effect besides the image it reads: a sampler of its shader (screenAt of
     * utils/screenEffect.glsl reads it) on this texture unit, one a Material takes (Material.setTextureChannel)
     * that neither another image of the pass nor a table of the effect uses.
     */
    public ScreenEffectRoute addImage(String uniform, int unit, ScreenEffectSurface surface) {
        return add(uniform, unit, Objects.requireNonNull(surface, "surface"), false);
    }

    /**
     * The pass reads the glow the draws of the view gave (Material.setGlow), linear and above 1 where it is strong,
     * besides the image it reads: a sampler of its shader (screenAt of utils/screenEffect.glsl reads it) on this texture
     * unit, one a Material takes (Material.setTextureChannel) that neither another image of the pass nor a table of the
     * effect uses. Read only where the uniform mlHasGlow is true. For an effect whose
     * {@link ScreenEffect2D#readsGlow} is true.
     */
    public ScreenEffectRoute addGlow(String uniform, int unit) {
        return add(uniform, unit, null, true);
    }

    private ScreenEffectRoute add(String uniform, int unit, ScreenEffectSurface surface, boolean glow) {
        Objects.requireNonNull(uniform, "uniform");
        if (imageCount == uniforms.length) {
            uniforms = Arrays.copyOf(uniforms, imageCount * 2);
            units = Arrays.copyOf(units, imageCount * 2);
            images = Arrays.copyOf(images, imageCount * 2);
            glows = Arrays.copyOf(glows, imageCount * 2);
        }
        uniforms[imageCount] = uniform;
        units[imageCount] = unit;
        images[imageCount] = surface;
        glows[imageCount] = glow;
        ++imageCount;
        routed = true;
        return this;
    }

    // ---- Plan (ScreenEffectPasses) ----

    // As given to the hook; nothing of an effect kept
    void reset() {
        source = null;
        readsInput = false;
        target = null;
        blendMode = EBlendMode.NONE;
        routed = false;
        fine = false;
        for (int i = 0; i < imageCount; ++i) {
            uniforms[i] = null;
            images[i] = null;
        }
        imageCount = 0;
    }

    // True when the hook changed something
    boolean isRouted() {
        return routed;
    }

    // The default source of a routed pass: what the previous one wrote
    void resolveSource(ScreenEffectSurface previous) {
        if (source == null && !readsInput)
            source = previous;
    }

    // Null for the image given to the effect
    ScreenEffectSurface source() {
        return source;
    }

    // Null for the image of the chain
    ScreenEffectSurface target() {
        return target;
    }

    // Reads the image given to the effect and the glow as fine as they are, whatever it writes
    boolean isFine() {
        return fine;
    }

    // The image given to the effect is one of those read, once the source is resolved
    boolean readsGiven() {
        if (source == null)
            return true;
        for (int i = 0; i < imageCount; ++i) {
            if (images[i] == null && !glows[i])
                return true;
        }
        return false;
    }

    boolean readsGlow() {
        for (int i = 0; i < imageCount; ++i) {
            if (glows[i])
                return true;
        }
        return false;
    }

    EBlendMode blendMode() {
        return blendMode;
    }

    int images() {
        return imageCount;
    }

    String uniform(int image) {
        return uniforms[image];
    }

    int unit(int image) {
        return units[image];
    }

    // Null for the image given to the effect, and for the glow
    ScreenEffectSurface image(int image) {
        return images[image];
    }

    boolean isGlow(int image) {
        return glows[image];
    }

    boolean usesUnit(int unit) {
        for (int i = 0; i < imageCount; ++i) {
            if (units[i] == unit)
                return true;
        }
        return false;
    }

    // Why the pass can't be drawn, null when it can
    String refusal(ScreenEffect2D effect, boolean last) {
        if (!last && target == null)
            return "it writes the image of the chain before the last pass";
        if (last && target != null)
            return "the last pass writes into a work surface, not the image of the chain";
        if (last && blendMode != EBlendMode.NONE)
            return "it mixes with the image of the chain, which is always replaced";
        if (IsForeign(source, effect) || IsForeign(target, effect))
            return "it uses the work surface of another effect";
        if (target != null && source == target)
            return "it reads the surface it writes";
        for (int i = 0; i < imageCount; ++i) {
            if (IsForeign(images[i], effect))
                return "it uses the work surface of another effect";
            if (target != null && images[i] == target)
                return "it reads the surface it writes";
            if (glows[i] && !effect.readsGlow())
                return "it reads the glow of the view, and its readsGlow() is false";
            // One texture per unit: the others would be read in its place
            String unit = TextureUnits.Refusal(units[i]);
            if (unit != null)
                return unit;
            if (effect.hasTableOn(units[i]))
                return "an image is on the texture unit " + units[i] + " of a table of the effect";
            for (int j = 0; j < i; ++j) {
                if (units[j] == units[i])
                    return "two images are on the texture unit " + units[i];
            }
        }
        return null;
    }

    private static boolean IsForeign(ScreenEffectSurface surface, ScreenEffect2D effect) {
        return surface != null && surface.effect() != effect;
    }
}
