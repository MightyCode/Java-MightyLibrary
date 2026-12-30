package io.github.mightycode.mightylib.resources.screeneffect;

import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectPreset;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * A preset of full screen effects as a resource, applied by {@code ScreenEffects2D.transitionTo}: its values, read
 * from its file or given by the code, and the textures of the color lookup tables it names, loaded along with it.
 */
public final class ScreenEffectPresetData extends SingleSourceDataType {
    private ScreenEffectPreset preset;

    /** The preset of a file, read by the reader of its extension. */
    public ScreenEffectPresetData(String dataName, String path) {
        super(TYPE_SET_UP.THREAD_CONTEXT, dataName, path);
    }

    /**
     * A preset made by the code. Added to the resources ({@code Resources.addResourceAndSetUp}), it loads the
     * textures of the tables it names.
     */
    public ScreenEffectPresetData(String dataName, ScreenEffectPreset preset) {
        this(dataName, (String) null);
        setPreset(preset);
    }

    @Override
    protected DataType createReloadCopy() {
        return validPath() ? new ScreenEffectPresetData(getDataName(), path())
                : new ScreenEffectPresetData(getDataName(), preset);
    }

    @Override
    protected void swapContent(DataType copy) {
        ScreenEffectPresetData other = (ScreenEffectPresetData) copy;
        ScreenEffectPreset otherPreset = other.preset;
        other.preset = preset;
        preset = otherPreset;
    }

    /** Called by the reader of its file. */
    public void setPreset(ScreenEffectPreset preset) {
        this.preset = Objects.requireNonNull(preset, "The preset");
    }

    /** {@code null} until its file, if any, is read; another object after each reload of the file. */
    public ScreenEffectPreset preset() {
        return preset;
    }

    // The texture of a table, found by the loader
    void loadWith(TextureData table) {
        addLooseDependency(table);
    }

    @Override
    protected boolean internLoad() {
        return preset != null;
    }

    @Override
    protected void internCancelPreload() {
        internUnload();
    }

    @Override
    protected void internUnload() {
        // No file to read it again from: kept as long as the data
        if (validPath())
            preset = null;
    }

    @Override
    protected void describeDetails(JSONObject details) {
        if (preset == null)
            return;
        Set<String> effects = new TreeSet<>();
        for (int i = 0; i < preset.size(); ++i)
            effects.add(preset.effect(i));
        details.put("effects", new JSONArray(effects));
    }
}
