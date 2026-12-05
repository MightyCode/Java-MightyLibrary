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
        return SVGData.problemSummary(counts);
    }
}
