package io.github.mightycode.mightylib.utils.valueDebug;

import java.util.Collection;

/** Text of a part of an array, values separated by ", ", for a debug message (Logger.Debug). */
public final class TableDebug {
    private TableDebug() {
    }

    // The values from start (included) to end (excluded)
    public static String Part(double[] table, int start, int end) {
        StringBuilder text = new StringBuilder();
        for (int i = start; i < end; ++i)
            text.append(i > start ? ", " : "").append(table[i]);
        return text.toString();
    }

    public static String Part(float[] table, int start, int end) {
        StringBuilder text = new StringBuilder();
        for (int i = start; i < end; ++i)
            text.append(i > start ? ", " : "").append(table[i]);
        return text.toString();
    }

    public static String Part(int[] table, int start, int end) {
        StringBuilder text = new StringBuilder();
        for (int i = start; i < end; ++i)
            text.append(i > start ? ", " : "").append(table[i]);
        return text.toString();
    }

    public static String Part(boolean[] table, int start, int end) {
        StringBuilder text = new StringBuilder();
        for (int i = start; i < end; ++i)
            text.append(i > start ? ", " : "").append(table[i]);
        return text.toString();
    }

    public static String Of(double[] table) {
        return Part(table, 0, table.length);
    }

    public static String Of(float[] table) {
        return Part(table, 0, table.length);
    }

    public static String Of(int[] table) {
        return Part(table, 0, table.length);
    }

    public static String Of(boolean[] table) {
        return Part(table, 0, table.length);
    }

    public static String Of(Collection<Integer> table) {
        return Of(table.stream().mapToInt(Integer::intValue).toArray());
    }
}
