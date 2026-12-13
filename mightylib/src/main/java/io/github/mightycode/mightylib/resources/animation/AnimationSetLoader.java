package io.github.mightycode.mightylib.resources.animation;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.ResourceLoader;

import java.util.Map;

/**
 * Loads the sets of animations of the resources (AnimationSetData): every file of the sources whose extension has a
 * reader of sets (Resources.readers(): the JSON format of the engine .anim, those the plugins register), named by its
 * file name without extension.
 */
public final class AnimationSetLoader extends ResourceLoader {
    @Override
    public Class<? extends DataType> getType() {
        return AnimationSetData.class;
    }

    @Override
    public String getResourceNameType() {
        return "AnimationSetData";
    }

    @Override
    public void create(Map<String, DataType> data) {
        exploreResourcesFile(data, "");
    }

    @Override
    public void fileDetected(Map<String, DataType> data, String currentPath, String name) {
        data.put(name, new AnimationSetData(name, currentPath));
    }

    @Override
    public String filterFile(String path) {
        if (resources().readers().find(AnimationSetData.class, path) == null)
            return null;

        return getFileName(path);
    }

    // Needs the TextureData loader registered first (its fallback is the texture of this one)
    @Override
    public DataType createFallback() {
        return new FallbackAnimationSetData(resources());
    }

    @Override
    public void initWithFile(DataType dataType) {
        if (!(dataType instanceof AnimationSetData))
            return;

        AnimationSetData set = (AnimationSetData) dataType;
        IResourceReader<AnimationSetData> reader = resources().readers().find(AnimationSetData.class, set.path());
        if (reader == null)
            throw new ResourceException(set.path() + ": no reader of sets of animations for this extension (read: "
                    + String.join(", ", resources().readers().extensions(AnimationSetData.class)) + ")");

        reader.read(set, resources());
    }
}
