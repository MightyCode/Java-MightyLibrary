package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.graphics.GLElement;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer.internal.FullScreenPass;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.ETextureColorSpace;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.Objects;

/**
 * A named value of a full screen effect, declared by the effect and sent to its shader: a number, a vector, a color
 * or a color lookup table. The game changes it at any time (each frame for a value that follows the music), and a
 * preset of the chain ({@link ScreenEffectPreset}) fades it to another value. A value tweaked by hand (the command
 * tweak, group screen_effects) is the one read and drawn until the tweak is reset. Main thread.
 */
public final class ScreenEffectParameter {
    private final String name;
    private final EScreenEffectParameter kind;
    private final int components;
    private final float min;
    private final float max;
    private final float[] values = new float[4];
    // What a tweak holds in place of the value given: the components of held (one bit each), a texture (null: none)
    private final float[] held = new float[4];
    private int heldComponents;
    private String heldTexture;

    // What the shader reads
    private final ShaderValue value;
    private float sentNumber = Float.NaN;

    // A table: the texture shown, the one it fades from (null: none) and how far the fade is (1: done)
    private String texture;
    private String fromTexture;
    private float mix = 1f;
    // Where the fade in progress started (above 0: a fade turned back to the table it was leaving)
    private float mixStart;
    // The table shown was not ready at the last draw: the one it leaves is kept, shown alone, until it is
    private boolean awaited;
    private final int unit;
    private final ShaderValue fromUnitValue;
    private final ShaderValue mixValue;
    private float sentMix = Float.NaN;
    private final Vector2f sizes = new Vector2f();
    private final ShaderValue sizesValue;
    private final LutSource shown = new LutSource();
    private final LutSource from = new LutSource();

    // A number between its bounds
    ScreenEffectParameter(String name, String uniform, float value, float min, float max) {
        this(name, EScreenEffectParameter.NUMBER, 1, min, max, new ShaderValue(uniform, Float.class, 0f), 0, uniform);
        if (!(min <= max))
            throw new IllegalArgumentException("The bounds of the parameter " + name + " are not ordered: " + min
                    + ", " + max);
        setNumber(value);
    }

    // A vector of 2 to 4 components, or a color (4)
    ScreenEffectParameter(String name, String uniform, EScreenEffectParameter kind, float... components) {
        this(name, kind, components.length, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY,
                VectorValue(uniform, components.length), 0, uniform);
        System.arraycopy(components, 0, values, 0, components.length);
    }

    // A table read on two texture units (unit and unit + 1)
    ScreenEffectParameter(String name, String uniform, int unit, String texture) {
        this(name, EScreenEffectParameter.LUT, 0, 0f, 1f, new ShaderValue(uniform, Integer.class, unit), unit,
                uniform);
        this.texture = Objects.requireNonNull(texture, "texture");
    }

    private ScreenEffectParameter(String name, EScreenEffectParameter kind, int components, float min, float max,
                                  ShaderValue value, int unit, String uniform) {
        this.name = Objects.requireNonNull(name, "name");
        Objects.requireNonNull(uniform, "uniform");
        this.kind = kind;
        this.components = components;
        this.min = min;
        this.max = max;
        this.value = value;
        this.unit = unit;
        boolean lut = kind == EScreenEffectParameter.LUT;
        fromUnitValue = lut ? new ShaderValue(uniform + "From", Integer.class, unit + 1) : null;
        mixValue = lut ? new ShaderValue(uniform + "Mix", Float.class, 1f) : null;
        sizesValue = lut ? new ShaderValue(uniform + "Sizes", Vector2f.class, sizes) : null;
    }

    private static ShaderValue VectorValue(String uniform, int components) {
        switch (components) {
            case 2:
                return new ShaderValue(uniform, Vector2f.class, new Vector2f());
            case 3:
                return new ShaderValue(uniform, Vector3f.class, new Vector3f());
            case 4:
                return new ShaderValue(uniform, Vector4f.class, new Vector4f());
            default:
                throw new IllegalArgumentException("A vector parameter has 2 to 4 components: " + components);
        }
    }

    /** The name of the parameter in its effect: how a preset finds it. */
    public String name() {
        return name;
    }

    public EScreenEffectParameter kind() {
        return kind;
    }

    /** Numbers in the value: 1 for a number, 2 to 4 for a vector, 4 for a color, 0 for a table. */
    public int components() {
        return components;
    }

    /** The lowest value of a number (no bound for the other kinds). */
    public float min() {
        return min;
    }

    /** The highest value of a number (no bound for the other kinds). */
    public float max() {
        return max;
    }

    // ---- Numbers ----

    /** The number, or the first component of a vector or of a color. */
    public float getNumber() {
        return get(0);
    }

    /**
     * Changes a number, clamped to its bounds.
     * @throws IllegalStateException when the parameter is not a number
     */
    public ScreenEffectParameter setNumber(float number) {
        check(EScreenEffectParameter.NUMBER);
        values[0] = Clamp(number, min, max);
        return this;
    }

    /** A component of the value (0 to 3; 0 beyond those of the parameter). */
    public float get(int component) {
        return (heldComponents & 1 << component) != 0 ? held[component] : values[component];
    }

    /**
     * Changes a vector or a color: the components the parameter does not have are ignored.
     * @throws IllegalStateException when the parameter is a number or a table
     */
    public ScreenEffectParameter set(float x, float y, float z, float w) {
        if (kind != EScreenEffectParameter.VECTOR && kind != EScreenEffectParameter.COLOR)
            throw new IllegalStateException("The parameter " + name + " is a " + kind + ", not a vector or a color");
        values[0] = x;
        values[1] = y;
        values[2] = components > 2 ? z : 0f;
        values[3] = components > 3 ? w : 0f;
        return this;
    }

    /**
     * Changes a color (sRGB, copied).
     * @throws IllegalStateException when the parameter is not a color
     */
    public ScreenEffectParameter setColor(Color4f color) {
        check(EScreenEffectParameter.COLOR);
        return set(color.getR(), color.getG(), color.getB(), color.getA());
    }

    /** Writes the color in out and returns it. */
    public Color4f getColor(Color4f out) {
        out.set(get(0), get(1), get(2), get(3));
        return out;
    }

    // ---- Table ----

    /** The texture of a table (the one it fades to, during a fade); null for the other kinds. */
    public String getTexture() {
        return heldTexture != null ? heldTexture : texture;
    }

    /**
     * Shows the table of this texture at once (a fade in progress stops).
     * @throws IllegalStateException when the parameter is not a table
     */
    public ScreenEffectParameter setTexture(String texture) {
        check(EScreenEffectParameter.LUT);
        this.texture = Objects.requireNonNull(texture, "texture");
        endFade();
        return this;
    }

    /**
     * The texture a table fades from, null when it does not fade. Kept after the end of a fade while the table it
     * fades to is still loading: it is the one shown until then.
     */
    public String getFromTexture() {
        return heldTexture != null ? null : fromTexture;
    }

    /** How far a table is in its fade: 0 at the table it fades from, 1 (no fade) at its own. */
    public float getMix() {
        return heldTexture != null ? 1f : mix;
    }

    private void check(EScreenEffectParameter expected) {
        if (kind != expected)
            throw new IllegalStateException("The parameter " + name + " is a " + kind + ", not a " + expected);
    }

    private static float Clamp(float number, float min, float max) {
        return Float.isNaN(number) ? min : Math.max(min, Math.min(max, number));
    }

    // ---- Tweaks (ScreenEffectTweaks) ----

    // The value given by the game, a preset or the effect, whatever a tweak holds
    float given(int component) {
        return values[component];
    }

    String givenTexture() {
        return texture;
    }

    void hold(int component, float number) {
        held[component] = kind == EScreenEffectParameter.NUMBER ? Clamp(number, min, max) : number;
        heldComponents |= 1 << component;
    }

    void holdTexture(String texture) {
        heldTexture = texture;
    }

    // Gives back count components from this one, and the texture
    void free(int component, int count) {
        for (int i = component; i < Math.min(4, component + count); ++i)
            heldComponents &= ~(1 << i);
        heldTexture = null;
    }

    void free() {
        free(0, 4);
    }

    // ---- Fade (the chain) ----

    // The current value given, to fade from
    void copyTo(float[] out) {
        System.arraycopy(values, 0, out, 0, 4);
    }

    // Between two values (amount from 0 to 1), a number clamped to its bounds
    void fade(float[] start, float[] end, float amount) {
        for (int i = 0; i < components; ++i)
            values[i] = start[i] + (end[i] - start[i]) * amount;
        if (kind == EScreenEffectParameter.NUMBER)
            values[0] = Clamp(values[0], min, max);
    }

    /*
     * Starts fading to the table of this texture. Between two tables, a fade to one of them goes on from where the
     * mix is (back to the one it was leaving, or on to the one it was reaching); a fade to a third one starts from
     * the nearest of the two (two tables are mixed, not three).
     */
    void fadeTo(String target) {
        if (fromTexture != null && target.equals(fromTexture)) {
            fromTexture = texture;
            texture = target;
            mix = 1f - mix;
            mixStart = mix;
            return;
        }
        if (fromTexture != null && target.equals(texture)) {
            mixStart = mix;
            return;
        }

        if (mix < 0.5f && fromTexture != null)
            texture = fromTexture;
        if (target.equals(texture)) {
            endFade();
            return;
        }
        fromTexture = texture;
        texture = target;
        mix = 0f;
        mixStart = 0f;
    }

    // amount: 0 where the fade started, 1 at its table (a curve may go beyond both); over: the last tick of the fade
    void fadeMix(float amount, boolean over) {
        if (fromTexture == null)
            return;
        mix = over ? 1f : Clamp(mixStart + (1f - mixStart) * amount, 0f, 1f);
        // A table still loading is not shown yet: the one it leaves stays until the draw that finds it ready
        if (over && !awaited)
            endFade();
    }

    private void endFade() {
        fromTexture = null;
        mix = 1f;
        mixStart = 0f;
        awaited = false;
    }

    // ---- Shader (the effect) ----

    void attach(FullScreenPass pass) {
        pass.optional(value);
        if (kind == EScreenEffectParameter.LUT)
            pass.optional(fromUnitValue).optional(mixValue).optional(sizesValue);
    }

    void detach() {
        shown.forget();
        from.forget();
    }

    /*
     * A table: true when its texture is loaded, on the card too, and is a strip (reported once per texture
     * otherwise). Its textures are then on the units of the material. While the table shown is loading, the one it
     * leaves is shown alone, even once the fade is over. A table it fades from that can't be mixed (not loaded,
     * another size) is dropped: the fade becomes a switch.
     */
    boolean resolveTable(Material material) {
        Resources resources = Views.engine().resources();
        // On its unit as soon as its data is there: the card loads it from then on
        boolean shownData = shown.resolve(resources, getTexture(), name);
        if (shownData)
            shown.bind(material, unit);
        if (!shownData || !OnCard(material, unit)) {
            if (getFromTexture() == null || !from.resolve(resources, fromTexture, name))
                return false;
            from.bind(material, unit + 1);
            if (!OnCard(material, unit + 1))
                return false;
            // The unit of the table shown reads a table too, whatever its part in the mix (none)
            if (!shownData)
                from.bind(material, unit, shown);
            awaited = true;
            sizes.set(from.size, from.size);
            return true;
        }

        awaited = false;
        if (getFromTexture() != null && mix >= 1f)
            endFade();
        if (getFromTexture() != null) {
            boolean mixable = from.resolve(resources, fromTexture, name) && from.size == shown.size;
            if (mixable) {
                from.bind(material, unit + 1);
                mixable = OnCard(material, unit + 1);
            } else if (from.size != 0 && from.size != shown.size) {
                Logger.Warn(Logger.CATEGORY_RESOURCES, "The color lookup tables " + fromTexture + " (" + from.size
                        + ") and " + texture + " (" + shown.size + ") have different sizes: switched without a fade");
            }
            if (!mixable)
                endFade();
        }

        // Without a fade both units read the same table
        boolean fading = getFromTexture() != null;
        if (!fading)
            shown.bind(material, unit + 1, from);
        sizes.set(shown.size, fading ? from.size : shown.size);
        return true;
    }

    // The texture of the unit is loaded on the card: until then a draw would read the fallback texture as a table
    private static boolean OnCard(Material material, int unit) {
        IRenderTextureBindable bound = material.getTextureChannel(unit);
        return !(bound instanceof GLElement) || ((GLElement) bound).isLoaded();
    }

    // The value as the shader reads it, before a pass
    void send() {
        switch (kind) {
            case NUMBER:
                if (get(0) != sentNumber) {
                    sentNumber = get(0);
                    value.setObject(sentNumber);
                }
                break;
            case LUT:
                // A table awaited has no part in the image yet
                float shownPart = awaited && heldTexture == null ? 0f : getMix();
                if (shownPart != sentMix) {
                    sentMix = shownPart;
                    mixValue.setObject(sentMix);
                }
                break;
            default:
                Object holder = value.getObject();
                if (holder instanceof Vector2f)
                    ((Vector2f) holder).set(get(0), get(1));
                else if (holder instanceof Vector3f)
                    ((Vector3f) holder).set(get(0), get(1), get(2));
                else
                    ((Vector4f) holder).set(get(0), get(1), get(2), get(3));
                break;
        }
    }

    // The texture of a table, read once per name: its size, and what was put on a unit of the material
    private static final class LutSource {
        private String resolved;
        private TextureData data;
        private int size;
        // The version of the data its size was read from (a reload may change it), -1 when none
        private int sizedVersion = -1;
        private boolean notAskedReported;
        private String bound;
        private Material boundTo;
        private int boundUnit;

        boolean resolve(Resources resources, String texture, String parameter) {
            if (!texture.equals(resolved)) {
                resolved = texture;
                data = resources.getResource(TextureData.class, texture);
                size = 0;
                sizedVersion = -1;
                notAskedReported = false;
                if (data == null)
                    report("The texture " + texture + " of the color lookup table " + parameter + " is unknown");
            }
            if (data == null)
                return false;
            if (!data.isLoaded()) {
                if (!data.isReferenced() && !notAskedReported) {
                    notAskedReported = true;
                    report("The texture " + texture + " of the color lookup table " + parameter + " is not loaded, "
                            + "and no batch asks for it: the effect is skipped until it is");
                }
                return false;
            }

            if (sizedVersion != data.getVersion()) {
                sizedVersion = data.getVersion();
                size = 0;
                try {
                    size = LutStrip.SizeOf(data.getWidth(), data.getHeight());
                } catch (ResourceException e) {
                    report("The texture " + texture + " is refused: " + e.getMessage());
                }
                if (size != 0 && data.getColorSpace() != ETextureColorSpace.LINEAR)
                    report("The color lookup table " + texture + " is declared in sRGB: its values are decoded "
                            + "when read, declare it with \"colorSpace\": \"linear\" in textures.json");
            }
            return size != 0;
        }

        private void report(String message) {
            Logger.Warn(Logger.CATEGORY_RESOURCES, message);
        }

        void bind(Material material, int unit) {
            bind(material, unit, this);
        }

        // On this unit; memory: the source that remembers what the unit holds
        void bind(Material material, int unit, LutSource memory) {
            if (memory.boundTo == material && memory.boundUnit == unit && resolved.equals(memory.bound))
                return;
            material.setTextureChannel(resolved, unit);
            memory.boundTo = material;
            memory.boundUnit = unit;
            memory.bound = resolved;
        }

        void forget() {
            bound = null;
            boundTo = null;
        }
    }
}
