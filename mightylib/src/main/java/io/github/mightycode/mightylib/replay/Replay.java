package io.github.mightycode.mightylib.replay;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * A run of a scene, from its start: what {@link Replays#take()} gives, and what {@link Replays#play} plays again. Kept
 * in a file ({@link #write}, {@link #Read}). It holds what the player did, the save they played and their options, and
 * the commands given to the game meanwhile. Immutable.
 *
 * <p>Played again, it runs these commands: play the file of somebody you trust.
 */
public final class Replay {
    /** The end of the name of its files. */
    public static final String EXTENSION = ".replay";

    private static final double NANO_TO_SEC = 1_000_000_000.0;
    private static final int MAGIC = 0x4D4C5250;
    // Changed when an older file can't be read any more
    private static final int FORMAT = 1;
    // A damaged length would ask for all the memory: more than the longest recording, or than the files it holds
    private static final int MAX_PART_BYTES = 80 * 1024 * 1024;

    final ReplayHeader header;
    // The devices before the first tick; empty when the recording ended before
    final byte[] start;
    // Each tick, then its devices
    final byte[] tape;

    Replay(ReplayHeader header, byte[] start, byte[] tape) {
        this.header = header;
        this.start = start;
        this.tape = tape;
    }

    /** The identifier of the scene, or the name of its class when it is not registered. */
    public String scene() { return header.sceneId != null ? header.sceneId : header.sceneClass; }

    /** The arguments the scene was set with. */
    public List<String> args() { return List.of(header.args); }

    public int ticks() { return header.ticks; }

    /** Real duration of its ticks, the loading of the scene not counted. */
    public double seconds() { return header.nanos / NANO_TO_SEC; }

    /** When the scene was set. */
    public Instant date() { return header.date; }

    /** The version of the game that recorded it, empty when it has none. */
    public String gameVersion() { return header.gameVersion; }

    /** The version of the engine that recorded it, empty when unknown. */
    public String engineVersion() { return header.engineVersion; }

    /** The error that stopped the game at its last tick, null when none did. */
    public String failure() { return header.failure; }

    // For the command replay
    JSONObject describe() {
        JSONObject json = new JSONObject().put("scene", scene()).put("args", new JSONArray(header.args))
                .put("ticks", ticks()).put("seconds", seconds()).put("date", header.date.toString())
                .put("project", header.project).put("gameVersion", header.gameVersion)
                .put("engineVersion", header.engineVersion).put("bytes", start.length + tape.length);
        json.put("saveSlot", header.saveSlot == null ? JSONObject.NULL : header.saveSlot);
        json.put("failure", header.failure == null ? JSONObject.NULL : header.failure);
        return json;
    }

    /** Writes it in this file, its folder created, at once: never half written. */
    public void write(Path file) throws IOException {
        Path target = file.toAbsolutePath();
        Path folder = target.getParent();
        if (folder == null)
            throw new IOException("Not a file: " + file);
        Files.createDirectories(folder);
        Path temporary = Files.createTempFile(folder, "replay", ".tmp");
        try {
            try (DataOutputStream out = new DataOutputStream(
                    new BufferedOutputStream(Files.newOutputStream(temporary)))) {
                out.writeInt(MAGIC);
                out.writeInt(FORMAT);
                // Not compressed above: the error of an old format is told, not the one of a damaged file
                try (DataOutputStream packed = new DataOutputStream(new GZIPOutputStream(out))) {
                    WritePart(packed, header.toJson().toString().getBytes(StandardCharsets.UTF_8));
                    WritePart(packed, start);
                    WritePart(packed, tape);
                }
            }
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /**
     * Reads a file of {@link #write}.
     * @throws IOException when it can't be read, is not a replay, is damaged, or is of another format
     */
    public static Replay Read(Path file) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (in.readInt() != MAGIC)
                throw new IOException("Not a replay: " + file);
            int format = in.readInt();
            if (format != FORMAT)
                throw new IOException("A replay of the format " + format + ", this engine reads the format " + FORMAT
                        + ": " + file);
            try (DataInputStream packed = new DataInputStream(new BufferedInputStream(new GZIPInputStream(in)))) {
                String header = new String(ReadPart(packed), StandardCharsets.UTF_8);
                Replay replay = new Replay(ReplayHeader.FromJson(new JSONObject(header)), ReadPart(packed),
                        ReadPart(packed));
                // The checksum of GZIP is checked at the end
                if (packed.read() != -1)
                    throw new IOException("Damaged replay, more than its content: " + file);
                return replay;
            }
        } catch (EOFException e) {
            throw new IOException("Damaged replay, cut: " + file, e);
        } catch (RuntimeException e) {
            throw new IOException("Damaged replay: " + file + " (" + e.getMessage() + ")", e);
        }
    }

    private static void WritePart(DataOutputStream out, byte[] part) throws IOException {
        out.writeInt(part.length);
        out.write(part);
    }

    private static byte[] ReadPart(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > MAX_PART_BYTES)
            throw new IOException("a part of " + length + " bytes");
        // Not an array of the length read: what a damaged file announces is not there
        byte[] part = in.readNBytes(length);
        if (part.length != length)
            throw new EOFException();
        return part;
    }

    @Override
    public String toString() {
        return "Replay (" + scene() + ", " + ticks() + " ticks" + (failure() == null ? "" : ", " + failure()) + ")";
    }
}
