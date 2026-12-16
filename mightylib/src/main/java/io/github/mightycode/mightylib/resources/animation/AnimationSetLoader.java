package io.github.mightycode.mightylib.resources.animation;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.ResourceLoader;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.TextureData;

import java.util.Map;

/**
 * Loads the sets of animations of the resources (AnimationSetData): every file of the sources whose extension has a
 * reader of sets (Resources.readers(): the JSON format of the engine .anim, the exports of Aseprite .aseprite.json,
 * those the plugins register), named by its file name without the extension of its reader.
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

    // The name: the file name without the extension of its reader (player.aseprite.json: player)
    @Override
    public String filterFile(String path) {
        String extension = resources().readers().extension(AnimationSetData.class, path);
        if (extension == null)
            return null;

        return path.substring(path.lastIndexOf('/') + 1, path.length() - extension.length());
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
        // Its sheet is loaded along with it (never waited for: the fallback texture is drawn meanwhile), so that a
        // set named by a script alone brings what it draws
        Resources resources = resources();
        if (resources.isExistingResource(TextureData.class, set.textureName()))
            set.addLooseDependency(resources.getResource(TextureData.class, set.textureName()));
    }
}
