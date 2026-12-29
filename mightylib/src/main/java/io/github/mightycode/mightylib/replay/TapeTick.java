package io.github.mightycode.mightylib.replay;

import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// One tick of the tape but its devices, which follow it (InputsAccess.IDeviceFrame)
final class TapeTick {
    // A command given from outside the game during the tick (standard input, debug server)
    static final class Command {
        final ECommandLevel level;
        final String line;

        Command(ECommandLevel level, String line) {
            this.level = level;
            this.line = line;
        }
    }

    // Bits of the first byte
    private static final int CHECKED = 1;
    private static final int NAMES = 2;
    private static final int COMMANDS = 4;
    private static final int KNOWN = CHECKED | NAMES | COMMANDS;

    private static final int MAX_NAMES = 10_000;
    private static final int MAX_TEXT = 16 * 1024 * 1024;

    // Real duration
    long nanos;
    List<Command> commands = List.of();
    // Of the values below; the list of the previous tick when it is the same
    List<String> names = List.of();
    int[] hashes = {};
    // False for a tick that did not reach its end (a crash)
    boolean checked;

    // previousNames: the ones of the last tick written
    void write(DataOutput out, List<String> previousNames) throws IOException {
        boolean named = checked && !names.equals(previousNames);
        out.writeByte((checked ? CHECKED : 0) | (named ? NAMES : 0) | (commands.isEmpty() ? 0 : COMMANDS));
        WriteLong(out, nanos);
        if (!commands.isEmpty()) {
            out.writeShort(commands.size());
            for (Command command : commands) {
                out.writeUTF(command.level.name());
                WriteText(out, command.line);
            }
        }
        if (named) {
            out.writeShort(names.size());
            for (String name : names)
                out.writeUTF(name);
        }
        if (checked) {
            for (int i = 0; i < names.size(); ++i)
                out.writeInt(hashes[i]);
        }
    }

    // Over the previous tick
    void read(DataInput in) throws IOException {
        int content = in.readUnsignedByte();
        if ((content & ~KNOWN) != 0)
            throw new IOException("not a tick: " + content);
        checked = (content & CHECKED) != 0;
        nanos = ReadLong(in);
        commands = List.of();
        if ((content & COMMANDS) != 0) {
            commands = new ArrayList<>();
            for (int left = in.readUnsignedShort(); left > 0; --left)
                commands.add(new Command(level(in.readUTF()), ReadText(in)));
        }
        if ((content & NAMES) != 0) {
            int count = in.readUnsignedShort();
            if (count > MAX_NAMES)
                throw new IOException("too many checks: " + count);
            String[] read = new String[count];
            for (int i = 0; i < count; ++i)
                read[i] = in.readUTF();
            names = Arrays.asList(read);
            hashes = new int[count];
        }
        if (checked) {
            for (int i = 0; i < names.size(); ++i)
                hashes[i] = in.readInt();
        }
    }

    // Of any length, unlike writeUTF: a command of the debug server may hold a whole script
    private static void WriteText(DataOutput out, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static String ReadText(DataInput in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > MAX_TEXT)
            throw new IOException("not the length of a command: " + length);
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static ECommandLevel level(String name) throws IOException {
        try {
            return ECommandLevel.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new IOException("unknown level of command " + name, e);
        }
    }

    // 7 bits per byte, the low ones first: 3 or 4 bytes for the duration of a tick
    private static void WriteLong(DataOutput out, long value) throws IOException {
        long left = value;
        while ((left & ~0x7FL) != 0) {
            out.writeByte((int) (left & 0x7F) | 0x80);
            left >>>= 7;
        }
        out.writeByte((int) left);
    }

    private static long ReadLong(DataInput in) throws IOException {
        long value = 0;
        for (int shift = 0; shift < Long.SIZE; shift += 7) {
            int read = in.readUnsignedByte();
            value |= (long) (read & 0x7F) << shift;
            if ((read & 0x80) == 0) {
                if (value < 0)
                    throw new IOException("negative duration");
                return value;
            }
        }
        throw new IOException("a number too long");
    }
}
