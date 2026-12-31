package io.github.mightycode.mightylib.resources.sound;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import io.github.mightycode.mightylib.sounds.ESoundOrder;
import io.github.mightycode.mightylib.sounds.ISoundBuffers;
import io.github.mightycode.mightylib.sounds.ISoundStreamSource;
import io.github.mightycode.mightylib.sounds.SoundLoadInfo;

import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * A sound as a resource, played by its name: an audio file decoded into a buffer of the sound device, or while it plays
 * for a long one ({@link #isStreamed}), or the description of a sound drawn from several of them ({@link #description}).
 */
public class SoundData extends SingleSourceDataType {
    // An Ogg at its highest quality: a bigger file for its duration is not expected
    private static final int MOST_OGG_BYTES_PER_SECOND = 500_000 / Byte.SIZE;

    // Null for an audio file; its variants are the sounds of its list, dependencies of this data
    private SoundDescription description;
    private List<SoundData> variants = Collections.emptyList();
    private int bufferId;
    // What the file gave, until it is loaded: one or the other
    private SoundLoadInfo tempInfo;
    private ISoundStreamSource tempSource;
    private boolean streamed;
    // What the sound keeps in memory: its samples (in OpenAL after the loading), or its file for a stream; 0 until the
    // file is read
    private long keptBytes;
    private int sampleRate;
    // In seconds, 0 until the file is read
    private float duration;
    private float loopStart;
    private float loopEnd;

    public SoundData(String dataName, String path) {
        super(TYPE_SET_UP.THREAD_CONTEXT, dataName, path);

        bufferId = -1;
    }

    @Override
    protected DataType createReloadCopy() {
        if (getClass() != SoundData.class)
            return null;
        SoundData copy = new SoundData(getDataName(), path());
        if (isDescribedByCode())
            copy.description = description;
        return copy;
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

        boolean otherStreamed = other.streamed;
        other.streamed = streamed;
        streamed = otherStreamed;

        long otherKept = other.keptBytes;
        other.keptBytes = keptBytes;
        keptBytes = otherKept;

        int otherRate = other.sampleRate;
        other.sampleRate = sampleRate;
        sampleRate = otherRate;

        float otherDuration = other.duration;
        other.duration = duration;
        duration = otherDuration;

        float otherLoopStart = other.loopStart;
        other.loopStart = loopStart;
        loopStart = otherLoopStart;

        float otherLoopEnd = other.loopEnd;
        other.loopEnd = loopEnd;
        loopEnd = otherLoopEnd;
    }

    /**
     * The decoded samples (16 bits), or the compressed file of a stream, once read; before, a guess from the file: a WAV
     * is already raw, a FLAC (lossless) about twice smaller, an OGG or MP3 about ten times smaller, an OGG big enough to
     * be surely streamed stays as it is. One just long enough, or with loop points, is counted as decoded until it is
     * read.
     */
    @Override
    public long estimatedCpuBytes() {
        if (keptBytes > 0)
            return keptBytes;

        long file = super.estimatedCpuBytes();
        if (file > 0 && IsOgg(path()) && (isAlwaysStreamed()
                || file >= (double) resources().soundStreamSeconds() * MOST_OGG_BYTES_PER_SECOND))
            return file;
        return file * CompressionRatio(path());
    }

    private static boolean IsOgg(String path) {
        return path != null && path.toLowerCase(Locale.ROOT).endsWith(".ogg");
    }

    static long CompressionRatio(String path) {
        if (path == null)
            return 1;

        String lower = path.toLowerCase(Locale.ROOT);
        if (IsOgg(path) || lower.endsWith(".mp3"))
            return 10;
        if (lower.endsWith(".flac"))
            return 2;

        return 1;
    }

    public void setSoundLoadInfo(SoundLoadInfo info) {
        // Read again before being loaded: what was read is not used
        if (tempInfo != info)
            releaseRead();

        tempInfo = info;
        if (info != null && info.getBuffer() != null) {
            streamed = false;
            keptBytes = (long) info.getBuffer().capacity() * Short.BYTES;
            sampleRate = info.getSampleRate();
            duration = info.duration();
            loopStart = 0;
            loopEnd = duration;
        }
    }

    /**
     * Called by the loader instead of {@link #setSoundLoadInfo} for a sound decoded while it plays: the source belongs
     * to this data, then to the sound device, which release it.
     */
    public void setStreamSource(ISoundStreamSource source) {
        Objects.requireNonNull(source, "The source of the sound");
        releaseRead();
        streamed = true;
        keptBytes = source.bytes();
        sampleRate = source.sampleRate();
        double rate = sampleRate;
        boolean endless = source.frames() == ISoundStreamSource.ENDLESS;
        duration = endless ? Float.POSITIVE_INFINITY : (float) (source.frames() / rate);
        loopStart = (float) (source.loopStart() / rate);
        loopEnd = endless ? duration : (float) (source.loopEnd() / rate);
        // Last: a source whose code throws above stays to the caller, that releases it
        tempSource = source;
    }

    private void releaseRead() {
        if (tempInfo != null)
            tempInfo.release();
        tempInfo = null;
        if (tempSource != null)
            tempSource.release();
        tempSource = null;
    }

    /**
     * Its file stays compressed in memory and is decoded while it plays (EngineConfig.setSoundStreamSeconds). False
     * until the file is read, and for a described sound, even when one of its variants is.
     */
    public boolean isStreamed() { return streamed; }

    /** Of this audio file, in samples per second; 0 until it is read, and for a described sound. */
    public int sampleRate() { return sampleRate; }

    /**
     * Where a loop of this audio file starts again, in seconds: 0 without loop points in the file.
     */
    public float loopStart() { return loopStart; }

    /** Where a loop of this audio file ends, in seconds: its duration without loop points in the file. */
    public float loopEnd() { return loopEnd; }

    private boolean hasLoopPoints() {
        return loopStart > 0 || loopEnd < duration;
    }

    /**
     * Makes this data a described sound, instead of {@link #setSoundLoadInfo}: called by the reader of its file, or by
     * the code on a data without file ({@code null} path), before it is added with
     * {@code Resources.addResourceAndSetUp}. Not with {@code addPreLoadedResource}, which does not look for the sounds
     * of the variants: the data would fail.
     */
    public void setDescription(SoundDescription description) {
        this.description = Objects.requireNonNull(description, "The description of the sound");
    }

    // Whatever its format and its length: a layer of a music
    boolean isAlwaysStreamed() {
        return false;
    }

    // No file to read its description again from: it is kept as long as the data
    boolean isDescribedByCode() {
        return !validPath() && description != null;
    }

    // Its variants cannot be used: the data fails without anything of its file
    void forgetDescription() {
        description = null;
    }

    /** What is drawn at each launch, and how; {@code null} for an audio file, and until the file, if any, is read. */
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
     * file is read, infinite for a stream without end ({@link ISoundStreamSource#ENDLESS}).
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
        if (description == null) {
            if (streamed)
                details.put("streamed", true);
            if (Float.isInfinite(duration))
                details.put("endless", true);
            if (hasLoopPoints())
                details.put("loopStart", loopStart).put("loopEnd", loopEnd);
            return;
        }
        JSONArray names = new JSONArray();
        for (SoundDescription.Variant variant : description.variants())
            names.put(variant.name());
        details.put("variants", names);
        if (description.order() != ESoundOrder.RANDOM)
            details.put("order", description.order().name().toLowerCase(Locale.ROOT));
        if (description.maxVoices() > 0)
            details.put("maxVoices", description.maxVoices());
        if (description.minInterval() > 0)
            details.put("minInterval", description.minInterval());
    }

    @Override
    protected boolean internLoad(){
        // Its variants have the samples
        if (description != null) {
            if (variants.isEmpty())
                throw new ResourceException("the sounds of its variants were not looked for (added by "
                        + "addPreLoadedResource instead of addResourceAndSetUp?)");
            return true;
        }

        if (bufferId != -1) {
            return false;
        }

        ISoundBuffers buffers = resources().soundBuffers();
        if (buffers == null) {
            Logger.Warn(Logger.CATEGORY_SOUND, "No sound service to load the sound " + path());
            return false;
        }

        if (tempSource != null) {
            // The sound service has it now, even if it refuses it
            bufferId = buffers.createStream(tempSource);
            tempSource = null;
        } else {
            bufferId = buffers.createBuffer(tempInfo);
            // The sound service has its own copy
            tempInfo.release();
            tempInfo = null;
        }

        if (bufferId == -1)
            Logger.Warn(Logger.CATEGORY_SOUND, "The buffer of the sound " + path() + " can't be created");
        return bufferId != -1;
    }


    // Preloaded then no longer wanted (or failed to load): what was read is freed
    @Override
    protected void internCancelPreload() {
        releaseRead();
        internUnload();
    }

    /** The buffer of the samples, or the stream, in the sound device; -1 until it is loaded, and always for a described sound. */
    public int getBufferId(){
        return bufferId;
    }

    @Override
    public void internUnload() {
        if (!isDescribedByCode())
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
