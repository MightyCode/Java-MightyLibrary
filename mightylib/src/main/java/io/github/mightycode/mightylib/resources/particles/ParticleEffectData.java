package io.github.mightycode.mightylib.resources.particles;

import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Objects;

/**
 * A particle effect as a resource, played by its name: its description, read from its file or given by the code, and
 * the textures and sets of animations its emitters name, loaded along with it.
 */
public final class ParticleEffectData extends SingleSourceDataType {
    private static final TextureData[] NO_TEXTURES = new TextureData[0];
    private static final AnimationSetData[] NO_ANIMATIONS = new AnimationSetData[0];

    private ParticleEffect effect;
    // By emitter, null for an emitter without one or whose name is unknown
    private TextureData[] textures = NO_TEXTURES;
    private AnimationSetData[] animations = NO_ANIMATIONS;

    /** The effect of a file, read by the reader of its extension. */
    public ParticleEffectData(String dataName, String path) {
        super(TYPE_SET_UP.THREAD_CONTEXT, dataName, path);
    }

    /**
     * An effect made by the code. Added to the resources ({@code Resources.addResourceAndSetUp}), its emitters find
     * the textures and the sets of animations they name; given as it is to the particles, they draw plain squares.
     */
    public ParticleEffectData(String dataName, ParticleEffect effect) {
        this(dataName, (String) null);
        setEffect(effect);
    }

    @Override
    protected DataType createReloadCopy() {
        return validPath() ? new ParticleEffectData(getDataName(), path())
                : new ParticleEffectData(getDataName(), effect);
    }

    @Override
    protected void swapContent(DataType copy) {
        ParticleEffectData other = (ParticleEffectData) copy;
        ParticleEffect otherEffect = other.effect;
        other.effect = effect;
        effect = otherEffect;

        TextureData[] otherTextures = other.textures;
        other.textures = textures;
        textures = otherTextures;

        AnimationSetData[] otherAnimations = other.animations;
        other.animations = animations;
        animations = otherAnimations;
    }

    /** Called by the reader of its file. */
    public void setEffect(ParticleEffect effect) {
        this.effect = Objects.requireNonNull(effect, "The effect");
    }

    /** {@code null} until its file, if any, is read. */
    public ParticleEffect effect() {
        return effect;
    }

    /**
     * The texture the emitter {@code emitter} of the {@link #effect()} names, {@code null} when it names none, when
     * the resources have none of this name, or for an effect that is not in the resources.
     */
    public TextureData texture(int emitter) {
        return emitter < textures.length ? textures[emitter] : null;
    }

    /** The set of animations of the emitter {@code emitter}, {@code null} as for {@link #texture(int)}. */
    public AnimationSetData animationSet(int emitter) {
        return emitter < animations.length ? animations[emitter] : null;
    }

    // Found by the loader: loaded along with this data
    void setImages(TextureData[] textures, AnimationSetData[] animations) {
        this.textures = textures;
        this.animations = animations;
        for (TextureData texture : textures) {
            if (texture != null)
                addLooseDependency(texture);
        }
        for (AnimationSetData animation : animations) {
            if (animation != null)
                addLooseDependency(animation);
        }
    }

    @Override
    protected boolean internLoad() {
        return effect != null;
    }

    @Override
    protected void internCancelPreload() {
        internUnload();
    }

    @Override
    protected void internUnload() {
        // No file to read it again from: kept as long as the data
        if (validPath())
            effect = null;
        textures = NO_TEXTURES;
        animations = NO_ANIMATIONS;
    }

    @Override
    protected void describeDetails(JSONObject details) {
        if (effect != null)
            details.put("emitters", new JSONArray(effect.names()));
    }
}
