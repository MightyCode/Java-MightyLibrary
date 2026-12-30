package io.github.mightycode.mightylib.resources.screeneffect;

import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectPreset;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.ResourceLoader;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.Map;

/**
 * Loads the presets of full screen effects of the resources (ScreenEffectPresetData): every file whose extension has a
 * reader of presets (.screeneffects, those the plugins register), named by its file name without this extension, and
 * those made by the code. Needs the loader of the textures registered first.
 */
public final class ScreenEffectPresetLoader extends ResourceLoader {
    @Override
    public Class<? extends DataType> getType() {
        return ScreenEffectPresetData.class;
    }

    @Override
    public String getResourceNameType() {
        return "ScreenEffectPresetData";
    }

    @Override
    public void create(Map<String, DataType> data) {
        exploreResourcesFile(data, "");
    }

    @Override
    public void fileDetected(Map<String, DataType> data, String currentPath, String name) {
        DataType previous = data.put(name, new ScreenEffectPresetData(name, currentPath));
        if (previous != null)
            Logger.Warn(Logger.CATEGORY_RESOURCES, "Name " + name + " of a preset of screen effects used by several "
                    + "files, " + currentPath + " replaces the other");
    }

    @Override
    public String filterFile(String path) {
        String extension = resources().readers().extension(ScreenEffectPresetData.class, path);
        return extension == null ? null
                : path.substring(path.lastIndexOf('/') + 1, path.length() - extension.length());
    }

    @Override
    public void initWithFile(DataType dataType) {
        if (!(dataType instanceof ScreenEffectPresetData))
            return;

        ScreenEffectPresetData data = (ScreenEffectPresetData) dataType;
        IResourceReader<ScreenEffectPresetData> reader = resources().readers()
                .find(ScreenEffectPresetData.class, data.path());
        if (reader == null)
            throw new ResourceException(data.path() + ": no reader of presets of screen effects for this extension "
                    + "(read: " + String.join(", ", resources().readers().extensions(ScreenEffectPresetData.class))
                    + ")");
        reader.read(data, resources());
        if (data.preset() == null)
            throw new ResourceException(data.path() + ": its reader gave no preset");
        findTables(data, data.path());
    }

    @Override
    protected void initWithoutFile(SingleSourceDataType dataType) {
        findTables((ScreenEffectPresetData) dataType, "Preset of screen effects " + dataType.getDataName());
    }

    // The tables are loaded along with the preset (never waited for: the chain shows the previous one meanwhile), so
    // that no batch has to name them again
    private void findTables(ScreenEffectPresetData data, String place) {
        ScreenEffectPreset preset = data.preset();
        for (int i = 0; i < preset.size(); ++i) {
            String texture = preset.texture(i);
            if (texture == null)
                continue;
            if (resources().isExistingResource(TextureData.class, texture))
                data.loadWith(resources().getResource(TextureData.class, texture));
            else
                Logger.Warn(Logger.CATEGORY_RESOURCES, place + ": effects." + preset.effect(i) + "."
                        + preset.parameter(i) + ": no texture " + texture + ", the effect is skipped with this table");
        }
    }
}
