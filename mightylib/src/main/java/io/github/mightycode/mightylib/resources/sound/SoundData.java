package io.github.mightycode.mightylib.resources.sound;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import io.github.mightycode.mightylib.sounds.ISoundBuffers;
import io.github.mightycode.mightylib.sounds.SoundLoadInfo;

import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * A sound as a resource, played by its name: an audio file decoded into a buffer of the sound device, or the
 * description of a sound drawn from several of them ({@link #description}).
 */
public class SoundData extends SingleSourceDataType {
    // Null for an audio file; its variants are the sounds of its list, dependencies of this data
    private SoundDescription description;
    private List<SoundData> variants = Collections.emptyList();
    private int bufferId;
    private SoundLoadInfo tempInfo;
    // Size of the samples once decoded (kept by OpenAL after the loading), 0 until the file is read
    private long decodedBytes;
    // In seconds, 0 until the file is read
    private float duration;

    public SoundData(String dataName, String path) {
        super(TYPE_SET_UP.THREAD_CONTEXT, dataName, path);

        bufferId = -1;
    }

    @Override
    protected DataType createReloadCopy() {
        return getClass() == SoundData.class ? new SoundData(getDataName(), path()) : null;
    }

    // The sources holding the previous buffer let it go when it is deleted (ISoundBuffers.deleteBuffer)
    @Override
    protected void swapContent(DataType copy) {
        SoundData other = (SoundData) copy;
        SoundDescription otherDescription = other.description;
        other.description = description;
        description = otherDescription;

        List<SoundData> otherVariants = other.variants;
        other.variants = variants;
        variants = otherVariants;

        int otherBuffer = other.bufferId;
        other.bufferId = bufferId;
        bufferId = otherBuffer;

        long otherDecoded = other.decodedBytes;
        other.decodedBytes = decodedBytes;
        decodedBytes = otherDecoded;

        float otherDuration = other.duration;
        other.duration = duration;
        duration = otherDuration;
    }

    /**
     * The decoded samples (16 bits) once read; before, a guess from the file: a WAV is already raw,
     * a FLAC (lossless) about twice smaller, an OGG or MP3 about ten times smaller.
     */
    @Override
    public long estimatedCpuBytes() {
        if (decodedBytes > 0)
            return decodedBytes;

        return super.estimatedCpuBytes() * CompressionRatio(path());
    }

    static long CompressionRatio(String path) {
        if (path == null)
            return 1;

        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".ogg") || lower.endsWith(".mp3"))
            return 10;
        if (lower.endsWith(".flac"))
            return 2;

        return 1;
    }

    public void setSoundLoadInfo(SoundLoadInfo info) {
        // Read again before being loaded: the previous samples are not used
        if (tempInfo != null && tempInfo != info)
            tempInfo.release();

        tempInfo = info;
        if (info != null && info.getBuffer() != null) {
            decodedBytes = (long) info.getBuffer().capacity() * Short.BYTES;
            duration = info.duration();
        }
    }

    /** Called by the reader of a file that describes a sound, instead of {@link #setSoundLoadInfo}. */
    public void setDescription(SoundDescription description) {
        this.description = Objects.requireNonNull(description, "The description of the sound");
    }

    // Its variants cannot be used: the data fails without anything of its file
    void forgetDescription() {
        description = null;
    }

    /** What is drawn at each launch, and how; {@code null} for an audio file, and until the file is read. */
    public SoundDescription description() {
        return description;
    }

    // The sounds of the variants of the description, in its order
    void setVariants(List<SoundData> variants) {
        this.variants = Collections.unmodifiableList(variants);
    }

    /**
     * The sounds of the variants of the {@link #description}, in its order, loaded along with this one; empty for an
     * audio file. Read-only.
     */
    public List<SoundData> variants() {
        return variants;
    }

    /**
     * How long the sound lasts at its normal pitch, in seconds, the longest variant for a described one; 0 until its
     * file is read.
     */
    public float duration() {
        if (description == null)
            return duration;
        float longest = 0;
        for (int i = 0; i < variants.size(); ++i)
            longest = Math.max(longest, variants.get(i).duration());
        return longest;
    }

    @Override
    protected void describeDetails(JSONObject details) {
        if (description == null)
            return;
        JSONArray names = new JSONArray();
        for (SoundDescription.Variant variant : description.variants())
            names.put(variant.name());
        details.put("variants", names);
        if (description.maxVoices() > 0)
            details.put("maxVoices", description.maxVoices());
        if (description.minInterval() > 0)
            details.put("minInterval", description.minInterval());
    }

    @Override
    protected boolean internLoad(){
        // Its variants have the samples
        if (description != null)
            return true;

        if (bufferId != -1) {
            return false;
        }

        ISoundBuffers buffers = resources().soundBuffers();
        if (buffers == null) {
            Logger.Warn(Logger.CATEGORY_SOUND, "No sound service to load the sound " + path());
            return false;
        }

        this.bufferId = buffers.createBuffer(tempInfo);
        // The sound service has its own copy
        tempInfo.release();
        tempInfo = null;

        if (bufferId == -1)
            Logger.Warn(Logger.CATEGORY_SOUND, "The buffer of the sound " + path() + " can't be created");
        return bufferId != -1;
    }


    // Preloaded then no longer wanted (or failed to load): the decoded samples are freed
    @Override
    protected void internCancelPreload() {
        if (tempInfo != null) {
            tempInfo.release();
            tempInfo = null;
        }

        internUnload();
    }

    /** The buffer of the samples in the sound device; -1 until it is loaded, and always for a described sound. */
    public int getBufferId(){
        return bufferId;
    }

    @Override
    public void internUnload() {
        description = null;
        variants = Collections.emptyList();
        if (this.bufferId != -1) {
            ISoundBuffers buffers = resources().soundBuffers();
            if (buffers != null)
                buffers.deleteBuffer(bufferId);
            // Loaded again by a reload
            this.bufferId = -1;
        }
    }
}
