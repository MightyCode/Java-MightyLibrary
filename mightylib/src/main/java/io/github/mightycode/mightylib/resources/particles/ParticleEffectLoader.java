package io.github.mightycode.mightylib.resources.particles;

import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.graphics.particles.ParticleEmitter;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.ResourceLoader;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.Map;

/**
 * Loads the particle effects of the resources (ParticleEffectData): every file whose extension has a reader of
 * effects (.particles, those the plugins register), named by its file name without this extension, and those made by
 * the code. Needs the loaders of the textures and of the sets of animations registered first.
 */
public final class ParticleEffectLoader extends ResourceLoader {
    @Override
    public Class<? extends DataType> getType() {
        return ParticleEffectData.class;
    }

    @Override
    public String getResourceNameType() {
        return "ParticleEffectData";
    }

    @Override
    public void create(Map<String, DataType> data) {
        exploreResourcesFile(data, "");
    }

    @Override
    public void fileDetected(Map<String, DataType> data, String currentPath, String name) {
        DataType previous = data.put(name, new ParticleEffectData(name, currentPath));
        if (previous != null)
            Logger.Warn(Logger.CATEGORY_RESOURCES, "Particle effect name " + name + " used by several files, "
                    + currentPath + " replaces the other");
    }

    @Override
    public String filterFile(String path) {
        String extension = resources().readers().extension(ParticleEffectData.class, path);
        return extension == null ? null
                : path.substring(path.lastIndexOf('/') + 1, path.length() - extension.length());
    }

    @Override
    public void initWithFile(DataType dataType) {
        if (!(dataType instanceof ParticleEffectData))
            return;

        ParticleEffectData data = (ParticleEffectData) dataType;
        IResourceReader<ParticleEffectData> reader = resources().readers().find(ParticleEffectData.class, data.path());
        if (reader == null)
            throw new ResourceException(data.path() + ": no reader of particle effects for this extension (read: "
                    + String.join(", ", resources().readers().extensions(ParticleEffectData.class)) + ")");
        reader.read(data, resources());
        if (data.effect() == null)
            throw new ResourceException(data.path() + ": its reader gave no effect");
        findImages(data, data.path());
    }

    @Override
    protected void initWithoutFile(SingleSourceDataType dataType) {
        findImages((ParticleEffectData) dataType, "Particle effect " + dataType.getDataName());
    }

    // What its emitters draw is loaded along with it (never waited for: the fallback texture is drawn meanwhile), so
    // that an effect named by a script alone brings its images. An unknown name leaves plain squares.
    private void findImages(ParticleEffectData data, String place) {
        Resources resources = resources();
        ParticleEffect effect = data.effect();
        TextureData[] textures = new TextureData[effect.emitterCount()];
        AnimationSetData[] animations = new AnimationSetData[effect.emitterCount()];
        for (int i = 0; i < textures.length; ++i) {
            ParticleEmitter emitter = effect.imageOf(i);
            // The image of the emitter it follows: an unknown name is told there
            boolean own = emitter == effect.emitter(i);
            String where = place + ": emitters." + effect.name(i) + ".";
            if (emitter.texture() != null) {
                if (resources.isExistingResource(TextureData.class, emitter.texture()))
                    textures[i] = resources.getResource(TextureData.class, emitter.texture());
                else if (own)
                    Logger.Warn(Logger.CATEGORY_RESOURCES, where + "texture: no texture " + emitter.texture()
                            + ", its particles are plain squares");
            }
            if (emitter.animation() != null) {
                if (resources.isExistingResource(AnimationSetData.class, emitter.animation()))
                    animations[i] = resources.getResource(AnimationSetData.class, emitter.animation());
                else if (own)
                    Logger.Warn(Logger.CATEGORY_RESOURCES, where + "animation: no set of animations "
                            + emitter.animation() + ", its particles are plain squares");
            }
        }
        data.setImages(textures, animations);
    }
}
