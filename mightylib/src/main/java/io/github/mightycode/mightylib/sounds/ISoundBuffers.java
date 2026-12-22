package io.github.mightycode.mightylib.sounds;

/**
 * Where the sounds keep their samples once loaded (SoundData), decoded or not: given to the resources by the engine, from its sound
 * service (Resources.setSoundBuffers). The buffers are made on any thread (the workers load the sounds), deleted on the
 * main one.
 */
public interface ISoundBuffers {
    // Any thread. A buffer holding the samples (mono or stereo, 16 bits), -1 if it fails (reported)
    int createBuffer(SoundLoadInfo info);

    /**
     * A sound decoded while it plays, designated as a buffer is: same numbers, same calls. Any thread. The source
     * belongs to the device from now on, which releases it: once deleted, or at once if it can't play it.
     *
     * @return -1 if it fails (reported)
     */
    int createStream(ISoundStreamSource source);

    // Main thread. The voices holding the buffer, or the stream, let it go, then it is deleted
    void deleteBuffer(int bufferId);
}
