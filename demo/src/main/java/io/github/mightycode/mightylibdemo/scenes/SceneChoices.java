package io.github.mightycode.mightylibdemo.scenes;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The scenes the menu offers, without GL: their names (class names relative to the package of the scenes, for example
 * sub.MyScene, see DemoScenes.RelativeName), minus the hidden ones, sorted by group then by the name shown (or by
 * name alone, or by date, see ESort). The name shown is the short one (MyScene), the relative one only when two
 * scenes have the same short name. The relative name stays the key of the scene (dates, descriptions, identifier).
 * An image reference (EDemoKind.REFERENCE) is only listed when the filter names it: nothing to try in it.
 */
final class SceneChoices {
    enum ESort {
        // The order of EDemoGroup, then the name; the scenes without group (another plugin) after, by name
        GROUP("Group"),
        NAME("Name"),
        // The newest first; the scenes without date after, by name
        ADDED("Last added"),
        MODIFIED("Last modified");

        private final String label;

        ESort(String label) {
            this.label = label;
        }

        String label() { return label; }

        ESort next() { return values()[(ordinal() + 1) % values().length]; }
    }


    static final class Entry {
        private final String name;
        private final String label;
        // Null: a scene the demo does not declare (another plugin)
        private EDemoGroup group;
        private EDemoKind kind;

        private Entry(String name, String label) {
            this.name = name;
            this.label = label;
        }

        /** The group the scene declares in DemoScenes, null for a scene of another plugin. */
        EDemoGroup group() { return group; }

        /** The kind the scene declares in DemoScenes, null for a scene of another plugin. */
        EDemoKind kind() { return kind; }

        /** The relative class name: the key of the scene. */
        String name() { return name; }

        /** The name shown in the list. */
        String label() { return label; }

        /** The class name without its package. */
        String shortName() { return ShortName(name); }
    }

    private final List<Entry> entries;
    private Map<String, SceneHistory.Dates> dates = Collections.emptyMap();
    private ESort sort = ESort.GROUP;

    /**
     * @param candidates the relative class names of the scenes
     * @param hidden     the names the menu does not offer
     */
    SceneChoices(Collection<String> candidates, Set<String> hidden) {
        Map<String, Integer> shortNameCount = new HashMap<>();
        List<String> visible = new ArrayList<>();
        for (String candidate : candidates) {
            if (hidden.contains(candidate))
                continue;

            visible.add(candidate);
            shortNameCount.merge(ShortName(candidate).toLowerCase(Locale.ROOT), 1, Integer::sum);
        }

        List<Entry> list = new ArrayList<>();
        for (String name : visible) {
            boolean shared = shortNameCount.get(ShortName(name).toLowerCase(Locale.ROOT)) > 1;
            list.add(new Entry(name, shared ? name : ShortName(name)));
        }

        entries = list;
        resort();
    }

    /** The dates of the scenes, by relative class name (SceneHistory); a scene missing has none. */
    void setDates(Map<String, SceneHistory.Dates> newDates) {
        dates = newDates;
        resort();
    }

    /**
     * The group and the kind of the scenes, by relative class name (DemoScenes); a scene missing from a map has
     * none: listed after the groups, found by its name only.
     */
    void setCategories(Map<String, EDemoGroup> groups, Map<String, EDemoKind> kinds) {
        for (Entry entry : entries) {
            entry.group = groups.get(entry.name);
            entry.kind = kinds.get(entry.name);
        }
        resort();
    }

    void setSort(ESort newSort) {
        sort = newSort;
        resort();
    }

    ESort sort() {
        return sort;
    }

    private void resort() {
        Comparator<Entry> byName = Comparator.comparing((Entry entry) -> entry.label.toLowerCase(Locale.ROOT))
                .thenComparing(entry -> entry.name);
        if (sort == ESort.NAME) {
            entries.sort(byName);
            return;
        }

        if (sort == ESort.GROUP) {
            entries.sort(Comparator.comparingInt((Entry entry) ->
                    entry.group == null ? Integer.MAX_VALUE : entry.group.ordinal()).thenComparing(byName));
            return;
        }

        // Newest first, no date last
        entries.sort(Comparator.comparingLong((Entry entry) -> -time(entry)).thenComparing(byName));
    }

    private long time(Entry entry) {
        SceneHistory.Dates entryDates = dates.get(entry.name);
        if (entryDates == null)
            return Long.MIN_VALUE + 1;

        return sort == ESort.ADDED ? entryDates.added() : entryDates.modified();
    }

    /** All the scenes offered without filter, sorted: every scene but the image references. */
    List<Entry> entries() {
        return filter("");
    }

    /**
     * The scenes whose short name or whose group (its label) contains the text, case ignored; with an empty text,
     * all of them but the image references.
     */
    List<Entry> filter(String text) {
        String wanted = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        List<Entry> result = new ArrayList<>();
        for (Entry entry : entries) {
            if (wanted.isEmpty() ? entry.kind != EDemoKind.REFERENCE : matches(entry, wanted))
                result.add(entry);
        }

        return result;
    }

    private static boolean matches(Entry entry, String wanted) {
        return entry.shortName().toLowerCase(Locale.ROOT).contains(wanted)
                || (entry.group != null && entry.group.label().toLowerCase(Locale.ROOT).contains(wanted));
    }

    private static String ShortName(String relativeName) {
        return relativeName.substring(relativeName.lastIndexOf('.') + 1);
    }
}
