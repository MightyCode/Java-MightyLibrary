package io.github.mightycode.mightylib.resources.sound.decoder;

import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.sounds.ISoundStreamSource;
import io.github.mightycode.mightylib.sounds.SoundLoadInfo;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.concurrent.CancellationException;

/**
 * Ogg Vorbis, decoded whole or while it plays. Its loop points are the tags of the file LOOPSTART with LOOPLENGTH or
 * LOOPEND (the end, excluded), in samples.
 */
public final class OggDecoder implements SoundDecoder {
    @Override
    public String[] extensions() {
        return new String[]{".ogg"};
    }

    @Override
    public SoundLoadInfo decode(ResourceSources sources, String path, Runnable checkCancelled) {
        ISoundStreamSource source = stream(sources, path, checkCancelled);
        try {
            return SoundLoadInfo.Read(source, checkCancelled);
        } catch (ResourceException | CancellationException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ResourceException("can't read the sound file " + path, e);
        } finally {
            source.release();
        }
    }

    /** The compressed file is kept in memory until the release. */
    @Override
    public ISoundStreamSource stream(ResourceSources sources, String path, Runnable checkCancelled) {
        ByteBuffer vorbis = null;
        ISoundStreamSource source = null;
        try {
            checkCancelled.run();
            vorbis = sources.readNative(path);
            source = new OggStreamSource(vorbis, path);
            return source;
        } catch (ResourceException | CancellationException e) {
            throw e;
        } catch (Exception e) {
            throw new ResourceException("can't read the sound file " + path, e);
        } finally {
            if (source == null && vorbis != null)
                MemoryUtil.memFree(vorbis);
        }
    }
}
