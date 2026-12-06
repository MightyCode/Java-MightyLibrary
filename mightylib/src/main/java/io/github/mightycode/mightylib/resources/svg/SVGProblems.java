package io.github.mightycode.mightylib.resources.svg;

import java.util.LinkedHashMap;
import java.util.Map;

// What a file uses that the reader does not support or that is invalid, counted by kind: one WARNING per file lists
// them all, instead of one per element
final class SVGProblems {
    private final Map<String, Integer> counts = new LinkedHashMap<>();

    void report(String problem) {
        counts.merge(problem, 1, Integer::sum);
    }

    boolean isEmpty() {
        return counts.isEmpty();
    }

    int count(String problem) {
        return counts.getOrDefault(problem, 0);
    }

    int kinds() {
        return counts.size();
    }

    Map<String, Integer> counts() {
        return counts;
    }

    // "problem (x3), other" in the order of their first report
    String summary() {
        return summary(counts);
    }

    static String summary(Map<String, Integer> counts) {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (builder.length() > 0)
                builder.append(", ");
            builder.append(entry.getKey());
            if (entry.getValue() > 1)
                builder.append(" (x").append(entry.getValue()).append(')');
        }
        return builder.toString();
    }
}
