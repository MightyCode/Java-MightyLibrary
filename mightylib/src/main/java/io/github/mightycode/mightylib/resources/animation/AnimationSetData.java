package io.github.mightycode.mightylib.resources.animation;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A set of animations as a resource: one texture and its named clips ({@link AnimationClip}), read from a file (the
 * JSON format of the engine, .anim, or another format of a reader) or made by the code ({@link #setContent}). A hot
 * reload exchanges the whole set: a player keeps its clip by name ({@link Animation}).
 */
public class AnimationSetData extends SingleSourceDataType {
    private String textureName;
    private Map<String, AnimationClip> clips;
    private AnimationClip[] clipArray;

    public AnimationSetData(String name, String path) {
        super(TYPE_SET_UP.THREAD_CONTEXT, name, path);

        empty();
    }

    private void empty() {
        textureName = "error";
        clips = Collections.emptyMap();
        clipArray = new AnimationClip[0];
    }

    @Override
    protected DataType createReloadCopy() {
        return getClass() == AnimationSetData.class ? new AnimationSetData(getDataName(), path()) : null;
    }

    @Override
    protected void swapContent(DataType copy) {
        AnimationSetData other = (AnimationSetData) copy;

        String otherTexture = other.textureName;
        other.textureName = textureName;
        textureName = otherTexture;

        Map<String, AnimationClip> otherClips = other.clips;
        other.clips = clips;
        clips = otherClips;

        AnimationClip[] otherArray = other.clipArray;
        other.clipArray = clipArray;
        clipArray = otherArray;
    }

    /**
     * The texture (a name of texture) and the clips of the set, in their order; called by the readers, or by the code
     * for a set without file. A loaded set is loaded again.
     * @throws IllegalArgumentException for two clips of the same name
     */
    public AnimationSetData setContent(String textureName, List<AnimationClip> clips) {
        Map<String, AnimationClip> byName = new LinkedHashMap<>();
        for (AnimationClip clip : clips) {
            if (byName.put(clip.name(), clip) != null)
                throw new IllegalArgumentException("Two clips named " + clip.name());
        }

        this.textureName = Objects.requireNonNull(textureName, "textureName");
        this.clips = Collections.unmodifiableMap(byName);
        this.clipArray = byName.values().toArray(new AnimationClip[0]);

        if (isLoaded() && isPreLoaded())
            load();

        return this;
    }

    @Override
    protected boolean internLoad() {
        return clipArray.length > 0 && resources().isExistingResource(TextureData.class, textureName);
    }

    /** The name of the texture of the frames ("error" while not read). */
    public String textureName() {
        return textureName;
    }

    /** The clip of this name, null if none. No allocation. */
    public AnimationClip clip(String name) {
        return clips.get(name);
    }

    public int clipCount() {
        return clipArray.length;
    }

    /** The clip of this index, in the order of the file. */
    public AnimationClip clip(int index) {
        return clipArray[index];
    }

    /** The names of the clips in the order of the file (a copy). */
    public List<String> clipNames() {
        return new ArrayList<>(clips.keySet());
    }

    @Override
    protected void describeDetails(JSONObject details) {
        details.put("texture", textureName);
        JSONArray names = new JSONArray();
        for (AnimationClip clip : clipArray)
            names.put(clip.name());
        details.put("clips", names);
    }

    @Override
    public void internUnload() {
        empty();
    }
}
