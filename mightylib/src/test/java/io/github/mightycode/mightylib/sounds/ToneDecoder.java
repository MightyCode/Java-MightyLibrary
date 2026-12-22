package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.sound.decoder.SoundDecoder;
import io.github.mightycode.mightylib.resources.source.ResourceSources;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

// The format of a game that can be streamed: a .tone file is the milliseconds of the sound, of the start and of the end
// of its loop, and its channels
final class ToneDecoder implements SoundDecoder {
    static final int RATE = 1000;

    // Those given, in their order
    final List<ToneSource> sources = new CopyOnWriteArrayList<>();
    volatile int failsAt = Integer.MAX_VALUE;

    static void write(Path folder, String name, float seconds, float loopStart, float loopEnd) throws IOException {
        write(folder, name, Math.round(seconds * RATE) + " " + Math.round(loopStart * RATE) + " "
                + Math.round(loopEnd * RATE) + " 1");
    }

    static void write(Path folder, String name, String content) throws IOException {
        Files.createDirectories(folder.resolve("sounds"));
        Files.writeString(folder.resolve("sounds/" + name + ".tone"), content);
    }

    ToneSource last() { return sources.get(sources.size() - 1); }

    @Override
    public String[] extensions() {
        return new String[]{".tone"};
    }

    @Override
    public ISoundStreamSource stream(ResourceSources files, String path, Runnable checkCancelled) {
        checkCancelled.run();
        try {
            String[] values = new String(files.open(path).readAllBytes(), StandardCharsets.UTF_8).split(" ");
            ToneSource source = new ToneSource(Integer.parseInt(values[3]), RATE, Integer.parseInt(values[0]),
                    Integer.parseInt(values[1]), Integer.parseInt(values[2]));
            source.failsAt = failsAt;
            sources.add(source);
            return source;
        } catch (IOException e) {
            throw new ResourceException("can't read " + path, e);
        }
    }

    @Override
    public SoundLoadInfo decode(ResourceSources files, String path, Runnable checkCancelled) {
        throw new AssertionError("Asked for a stream first, and read whole from it");
    }
}
