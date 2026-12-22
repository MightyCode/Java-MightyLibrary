package io.github.mightycode.mightylib.resources.sound.decoder;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.sounds.ISoundStream;
import io.github.mightycode.mightylib.sounds.ISoundStreamSource;
import io.github.mightycode.mightylib.sounds.SoundLoadInfo;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Ogg files read chunk after chunk (no OpenAL needed): the same samples whatever the chunks and the moves, the loop
 * points of the tags, stopped between two chunks.
 */
class SoundDecodingTest {
    private static final ResourceSources SOURCES = ResourceSources.of(
            new FolderSource(TestFiles.path("sounds")));
    private static final String FILE = "selectogg.ogg";
    // A second in stereo, no two places alike, with loop points (tools/generate_sounds.py)
    private static final String LOOPED = "looped.ogg";
    private static final int LOOPED_FRAMES = 44100;
    private static final Path MUSIC = Paths.get("../resources/sounds/loopmusic.ogg");

    private static ISoundStreamSource source(String file) {
        return new OggDecoder().stream(SOURCES, file, () -> {});
    }

    private static short[] whole(String file) {
        SoundLoadInfo info = new OggDecoder().decode(SOURCES, file, () -> {});
        try {
            short[] samples = new short[info.getBuffer().remaining()];
            info.getBuffer().get(samples);
            return samples;
        } finally {
            info.release();
        }
    }

    // As many samples per channel as wanted, or up to the end, in chunks of this size at most
    private static short[] read(ISoundStream stream, int channels, int wanted, int chunk) {
        short[] samples = new short[wanted * channels];
        ShortBuffer buffer = MemoryUtil.memAllocShort(chunk * channels + 1);
        try {
            int done = 0;
            while (done < wanted) {
                // Not from the start of the buffer, a sample is left alone
                buffer.clear().position(1).limit(1 + Math.min(chunk, wanted - done) * channels);
                int read = stream.read(buffer);
                assertEquals(1 + read * channels, buffer.position(), "moved after the samples");
                if (read == 0)
                    break;
                buffer.flip().position(1);
                buffer.get(samples, done * channels, read * channels);
                done += read;
            }
            return Arrays.copyOf(samples, done * channels);
        } finally {
            MemoryUtil.memFree(buffer);
        }
    }

    @Test
    void chunksGiveTheSameSamplesAsTheWholeFile() {
        for (String file : List.of(FILE, LOOPED)) {
            short[] whole = whole(file);
            ISoundStreamSource source = source(file);
            try {
                assertEquals(whole.length, source.frames() * source.channels(), file);
                for (int chunk : new int[]{1, 7, 100, 4096, 1_000_000}) {
                    try (ISoundStream stream = source.open()) {
                        assertArrayEquals(whole, read(stream, source.channels(), (int) source.frames(), chunk),
                                file + " by " + chunk);
                        assertEquals(0, read(stream, source.channels(), 10, 10).length, "at the end");
                    }
                }
            } finally {
                source.release();
            }
        }
    }

    @Test
    void aMoveIsExactToTheSample() {
        short[] whole = whole(LOOPED);
        ISoundStreamSource source = source(LOOPED);
        Random random = new Random(1);
        try (ISoundStream stream = source.open()) {
            for (int i = 0; i < 300; ++i) {
                int frame = random.nextInt(LOOPED_FRAMES);
                stream.seek(frame);
                int length = Math.min(500, LOOPED_FRAMES - frame);
                assertArrayEquals(Arrays.copyOfRange(whole, frame * 2, (frame + length) * 2),
                        read(stream, 2, 500, 200), "from " + frame);
            }
            stream.seek(LOOPED_FRAMES);
            assertEquals(0, read(stream, 2, 10, 10).length);
            stream.seek(0);
            assertArrayEquals(whole, read(stream, 2, LOOPED_FRAMES, 1000), "again from the start");
            assertThrows(IllegalArgumentException.class, () -> stream.seek(-1));
            assertThrows(IllegalArgumentException.class, () -> stream.seek(LOOPED_FRAMES + 1));
        } finally {
            source.release();
        }
    }

    @Test
    void twoReadingsDoNotDisturbEachOther() {
        short[] whole = whole(LOOPED);
        ISoundStreamSource source = source(LOOPED);
        try (ISoundStream first = source.open(); ISoundStream second = source.open()) {
            second.seek(20000);
            for (int i = 0; i < 10; ++i) {
                assertArrayEquals(Arrays.copyOfRange(whole, i * 2000, (i + 1) * 2000), read(first, 2, 1000, 300));
                assertArrayEquals(Arrays.copyOfRange(whole, 40000 + i * 2000, 40000 + (i + 1) * 2000),
                        read(second, 2, 1000, 300));
            }
        } finally {
            source.release();
        }
    }

    @Test
    void theTagsOfTheFileGiveItsLoop() throws IOException {
        List<String> warnings = warnings(() -> {
            ISoundStreamSource looped = source(LOOPED);
            assertEquals(2, looped.channels());
            assertEquals(44100, looped.sampleRate());
            assertEquals(LOOPED_FRAMES, looped.frames());
            assertTrue(looped.hasLoopPoints());
            assertEquals(11000, looped.loopStart());
            assertEquals(31000, looped.loopEnd());
            looped.release();

            ISoundStreamSource plain = source(FILE);
            assertFalse(plain.hasLoopPoints());
            assertEquals(0, plain.loopStart());
            assertEquals(plain.frames(), plain.loopEnd());
            plain.release();
        });
        assertEquals(List.of(), warnings);
        assertEquals(Files.size(TestFiles.path("sounds/" + LOOPED)), bytesOf(LOOPED));
    }

    private static long bytesOf(String file) {
        ISoundStreamSource source = source(file);
        long bytes = source.bytes();
        source.release();
        return bytes;
    }

    private static List<String> warnings(Runnable task) {
        List<String> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING && entry.message().contains("loop points"))
                warnings.add(entry.message());
        };
        Logger.AddListener(listener);
        try {
            task.run();
        } finally {
            Logger.RemoveListener(listener);
        }
        return warnings;
    }

    private static void assertLoop(long start, long end, String... tags) {
        assertEquals(List.of(), warnings(() -> assertArrayEquals(new long[]{start, end},
                OggStreamSource.Loop(List.of(tags), 1000, "music.ogg"), String.join(", ", tags))));
    }

    private static void assertWrongLoop(String... tags) {
        List<String> warnings = warnings(() -> assertArrayEquals(new long[]{0, 1000},
                OggStreamSource.Loop(List.of(tags), 1000, "music.ogg"), String.join(", ", tags)));
        assertEquals(1, warnings.size(), String.join(", ", tags));
        assertTrue(warnings.get(0).contains("music.ogg"));
    }

    @Test
    void theLoopIsItsStartWithItsLengthOrItsEnd() {
        assertLoop(0, 1000);
        assertLoop(0, 1000, "TITLE=LOOPSTART", "ARTIST", "=");
        assertLoop(100, 600, "LOOPSTART=100", "LOOPLENGTH=500");
        assertLoop(100, 600, "TITLE=a", "loopEnd= 600 ", "LoopStart=100");
        assertLoop(100, 1000, "LOOPSTART=100", "LOOPEND=1000");
        assertLoop(100, 600, "LOOPSTART=100", "LOOPEND=700", "LOOPLENGTH=500");

        assertWrongLoop("LOOPSTART=100");
        assertWrongLoop("LOOPLENGTH=500");
        assertWrongLoop("LOOPSTART=600", "LOOPEND=100");
        assertWrongLoop("LOOPSTART=600", "LOOPEND=600");
        assertWrongLoop("LOOPSTART=-1", "LOOPEND=600");
        assertWrongLoop("LOOPSTART=600", "LOOPLENGTH=401");
        assertWrongLoop("LOOPSTART=1.5", "LOOPLENGTH=100");
        assertWrongLoop("LOOPSTART=", "LOOPLENGTH=100");
        assertWrongLoop("LOOPSTART=1", "LOOPLENGTH=" + Long.MAX_VALUE);
    }

    // All that is read of the first bytes of a file in stereo, as much as it tells
    private static short[] readCut(byte[] bytes, int length) {
        ByteBuffer file = MemoryUtil.memAlloc(length);
        file.put(bytes, 0, length).flip();
        ISoundStreamSource source = new OggStreamSource(file, "cut.ogg");
        try (ISoundStream stream = source.open()) {
            short[] samples = read(stream, 2, Math.toIntExact(source.frames()) + 1000, 1000);
            assertEquals(source.frames(), samples.length / 2);
            return samples;
        } finally {
            source.release();
        }
    }

    // Cut in the middle: what is left is played, as much as the file tells
    @Test
    void aTruncatedFileIsReadToWhereItIsCut() throws IOException {
        byte[] bytes = Files.readAllBytes(TestFiles.path("sounds/" + LOOPED));
        // The length is the one of its last whole page: with a single page of sound, none is left
        for (int length : new int[]{bytes.length - 10, bytes.length * 3 / 4})
            assertEquals(0, readCut(bytes, length).length);

        // The music of the demo has many pages
        byte[] music = Files.readAllBytes(MUSIC);
        SoundLoadInfo info = new OggDecoder().decode(ResourceSources.of(new FolderSource(MUSIC.getParent())),
                MUSIC.getFileName().toString(), () -> {});
        short[] whole = new short[info.getBuffer().remaining()];
        info.getBuffer().get(whole);
        info.release();
        for (int length : new int[]{music.length - 10, music.length * 3 / 4, music.length / 2}) {
            short[] cut = readCut(music, length);
            // Its pages hold about the same time
            assertTrue(cut.length < whole.length && cut.length > (long) whole.length * length / music.length * 3 / 4,
                    cut.length + " of " + whole.length + " with " + length + " bytes");
            assertArrayEquals(Arrays.copyOf(whole, cut.length), cut);
        }

        // The tables of the codec, before the sound, take almost half of it
        ByteBuffer header = MemoryUtil.memAlloc(bytes.length / 4);
        header.put(bytes, 0, bytes.length / 4).flip();
        assertThrows(IllegalStateException.class, () -> new OggStreamSource(header, "header.ogg"));
        MemoryUtil.memFree(header);
    }

    @Test
    void checksTheCancellationBetweenChunks() {
        AtomicInteger checks = new AtomicInteger();
        assertThrows(CancellationException.class, () -> new OggDecoder().decode(SOURCES, LOOPED, () -> {
            if (checks.incrementAndGet() == 4)
                throw new CancellationException();
        }));
        assertEquals(4, checks.get(), "stopped at the check, not decoded to the end");
    }

    @Test
    void notAVorbisFileFails() {
        assertThrows(ResourceException.class, () -> source("sounds.gaintree"));
        ResourceException error = assertThrows(ResourceException.class, () -> source("missing.ogg"));
        assertTrue(error.getMessage().contains("missing.ogg"));
    }

    @Test
    void theOtherFormatsAreDecodedWhole() {
        for (SoundDecoder decoder : List.of(new WavDecoder(), new Mp3Decoder(), new FlacDecoder()))
            assertNull(decoder.stream(SOURCES, "select" + decoder.extensions()[0].substring(1)
                    + decoder.extensions()[0], () -> {}));
    }

    @Test
    void releaseFreesOnlyNativeBuffers() {
        SoundLoadInfo info = new SoundLoadInfo(1, 44100, MemoryUtil.memAllocShort(16), true);
        info.release();
        assertNull(info.getBuffer());
        assertFalse(info.isNativeBuffer());
        // Released twice: nothing freed twice
        info.release();

        // A GC managed buffer must never be passed to memFree
        info = new SoundLoadInfo(1, 44100, org.lwjgl.BufferUtils.createShortBuffer(16), false);
        info.release();
        assertNull(info.getBuffer());
    }

    @Test
    void aMissingFileGivesAClearError() {
        NoSuchFileException error = assertThrows(NoSuchFileException.class, () -> SOURCES.readNative("missing.ogg"));
        assertTrue(error.getMessage().contains("missing.ogg"));
    }
}
