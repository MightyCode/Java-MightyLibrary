package io.github.mightycode.mightylib.resources.sound;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * A music as a resource, played by its name: its description, read from its file or given by the code, and the sounds of
 * its layers, loaded and released with it, decoded while they play whatever their length.
 */
public final class MusicData extends SingleSourceDataType {
    // Below, the precision of a duration in seconds
    private static final float SAME_LENGTH = 0.001f;

    private Music music;
    // One per layer, owned by this data: two layers of the same sound share it
    private List<SoundData> layers = Collections.emptyList();

    /** The music of a file, read by the reader of its extension. */
    public MusicData(String dataName, String path) {
        super(TYPE_SET_UP.THREAD_CONTEXT, dataName, path);
    }

    /** A music made by the code, to add with {@code Resources.addResourceAndSetUp}. */
    public MusicData(String dataName, Music music) {
        this(dataName, (String) null);
        setMusic(music);
    }

    @Override
    protected DataType createReloadCopy() {
        return validPath() ? new MusicData(getDataName(), path()) : new MusicData(getDataName(), music);
    }

    @Override
    protected void swapContent(DataType copy) {
        MusicData other = (MusicData) copy;
        Music otherMusic = other.music;
        other.music = music;
        music = otherMusic;

        List<SoundData> otherLayers = other.layers;
        other.layers = layers;
        layers = otherLayers;
    }

    /** Called by the reader of its file. */
    public void setMusic(Music music) {
        this.music = Objects.requireNonNull(music, "The music");
    }

    /** {@code null} until its file, if any, is read. */
    public Music music() {
        return music;
    }

    /** The sounds of the layers of the {@link #music}, in its order; empty until it is read. Read-only. */
    public List<SoundData> layers() {
        return layers;
    }

    /** How long it lasts, in seconds: its first layer; 0 until it is loaded, infinite for a music without end. */
    public float duration() {
        return layers.isEmpty() ? 0 : layers.get(0).duration();
    }

    // Name used as reference on the sounds of the layers
    String ownerName() {
        return "music:" + getDataName();
    }

    // Registered by the loader: loaded before this data, released with it
    void setLayers(List<SoundData> layers) {
        this.layers = Collections.unmodifiableList(layers);
        for (SoundData layer : layers)
            addDependency(layer);
    }

    @Override
    protected boolean internLoad() {
        if (layers.isEmpty())
            throw new ResourceException("the sounds of its layers were not looked for (added by addPreLoadedResource "
                    + "instead of addResourceAndSetUp?)");

        // One that failed does not stop this load: the beep replaces a sound, not a layer
        for (int i = 0; i < layers.size(); ++i) {
            if (!layers.get(i).isLoaded())
                throw new ResourceException("the sound of the layer " + music.layers().get(i).name() + ", "
                        + layers.get(i).getDataName() + ", failed to load");
        }

        SoundData first = layers.get(0);
        for (int i = 1; i < layers.size(); ++i) {
            SoundData layer = layers.get(i);
            String place = "the layer " + music.layers().get(i).name();
            String leader = "the first one, " + music.layers().get(0).name();
            if (layer.sampleRate() != first.sampleRate())
                throw new ResourceException(place + " has a sample rate of " + layer.sampleRate() + ", not "
                        + first.sampleRate() + " as " + leader);
            if (Float.isInfinite(layer.duration()) != Float.isInfinite(first.duration()))
                throw new ResourceException(place + (Float.isInfinite(first.duration()) ? " has an end, not "
                        : " has no end, unlike ") + leader);
            if (Math.abs(layer.duration() - first.duration()) > SAME_LENGTH)
                Logger.Warn(Logger.CATEGORY_RESOURCES, "Music " + getDataName() + ": " + place + " lasts "
                        + layer.duration() + " s, " + leader + ", " + first.duration() + " s: "
                        + (layer.duration() < first.duration() ? "completed by silence" : "cut"));
        }
        return true;
    }

    // Preloaded then no longer wanted, or failed to load
    @Override
    protected void internCancelPreload() {
        internUnload();
    }

    @Override
    protected void internUnload() {
        // No file to read it again from: kept as long as the data
        if (validPath())
            music = null;
        List<SoundData> released = new ArrayList<>(layers);
        layers = Collections.emptyList();
        for (SoundData layer : released) {
            removeDependency(layer);
            resources().releaseOwnedResource(layer, ownerName());
        }
    }

    @Override
    protected void describeDetails(JSONObject details) {
        if (music == null)
            return;
        JSONArray names = new JSONArray();
        for (Music.Layer layer : music.layers())
            names.put(layer.name());
        details.put("layers", names);
        if (!music.mixes().isEmpty())
            details.put("mixes", new JSONArray(music.mixes())).put("mix", music.startMix());
        if (music.bpm() > 0)
            details.put("bpm", music.bpm());
        if (Float.isInfinite(duration()))
            details.put("endless", true);
        else
            details.put("duration", duration());
    }
}
