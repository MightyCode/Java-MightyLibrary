package io.github.mightycode.mightylib.resources.sound;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.sounds.ISoundStreamSource;

import java.util.function.Supplier;

/**
 * The sound of a layer of a music, registered and owned by it beside the sound of the same file: always streamed. From a
 * file, or from the stream the code gives at each loading.
 */
final class MusicLayerData extends SoundData {
    // Null for a file. Written by the thread that reads the music, read by the one that reads this data
    private volatile Supplier<ISoundStreamSource> source;

    MusicLayerData(String dataName, String path, Supplier<ISoundStreamSource> source) {
        super(dataName, path);
        this.source = source;
    }

    @Override
    protected DataType createReloadCopy() {
        return new MusicLayerData(getDataName(), path(), source);
    }

    @Override
    boolean isAlwaysStreamed() {
        return true;
    }

    // True when this data reads the same as a layer of this file or stream: an unused one takes another stream (the
    // music of the code was replaced by one of the same name)
    boolean reads(String path, Supplier<ISoundStreamSource> source) {
        if (path != null)
            return path.equals(path());
        if (validPath())
            return false;
        if (this.source != source) {
            if (isReferenced() || isLoaded())
                return false;
            this.source = source;
        }
        return true;
    }

    // A new stream made by the code of the game
    ISoundStreamSource openSource() {
        ISoundStreamSource made;
        try {
            made = source.get();
        } catch (RuntimeException e) {
            throw new ResourceException("the code gave no stream for this layer", e);
        }
        if (made == null)
            throw new ResourceException("the code gave no stream for this layer (null)");
        return made;
    }
}
