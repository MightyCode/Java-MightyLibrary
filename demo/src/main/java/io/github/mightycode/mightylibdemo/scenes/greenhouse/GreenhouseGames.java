package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.saves.ESaveState;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SaveResult;
import io.github.mightycode.mightylib.saves.SaveSummary;
import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.saves.SlotEntry;
import io.github.mightycode.mightylib.saves.SlotList;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The greenhouses of the player for a menu, without GL: any number of them, each in a slot "greenhouse-n" beside those of
 * the other scenes, under the name the player gave. The last one written is the first.
 */
public final class GreenhouseGames {
    static final String PREFIX = "greenhouse-";
    /** The longest name of a greenhouse, in characters. */
    public static final int MAX_TITLE = 24;
    private static final Pattern NUMBERED = Pattern.compile(Pattern.quote(PREFIX) + "([0-9]{1,9})");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
            .withZone(ZoneId.systemDefault());

    /** A greenhouse as the menu shows it. */
    public static final class Line {
        private final SlotEntry entry;

        private Line(SlotEntry entry) { this.entry = entry; }

        public String slot() { return entry.name(); }

        /** The name given by the player; the one of the slot while it is not known. */
        public String title() {
            return entry.hasSummary() ? values().getString(GreenhouseGame.TITLE, slot()) : slot();
        }

        /** False also for a save not read yet. */
        public boolean isPlayable() {
            return entry.isReady() && entry.failure() == null
                    && (entry.state() == ESaveState.VALID || entry.state() == ESaveState.BACKUP);
        }

        /** What prevents the game from being played, or what to know before; empty for nothing. */
        public String problem() {
            if (!entry.isReady())
                return "";
            if (entry.failure() != null)
                return "can't be read now";
            switch (entry.state()) {
                case DAMAGED:
                    return "damaged";
                case TOO_RECENT:
                    return entry.namespace() == null || entry.namespace().equals(GreenhouseGame.NAMESPACE)
                            ? "update the game to play it" : "update " + entry.namespace() + " to play it";
                case BACKUP:
                    return "an earlier write" + (missingPlugins().isEmpty() ? "" : ", " + without());
                default:
                    return missingPlugins().isEmpty() ? "" : without();
            }
        }

        private String without() { return "without " + String.join(", ", missingPlugins()); }

        /** The mods taken out since, whose content the greenhouse keeps; empty for none. */
        public List<String> missingPlugins() { return entry.missingPlugins(); }

        /** In a line: the name, how far it is, and what is wrong. */
        public String text() {
            StringBuilder text = new StringBuilder(title());
            if (!entry.isReady())
                text.append("  ...");
            if (entry.hasSummary())
                text.append(", ").append(progress()).append(", ").append(date());
            return problem().isEmpty() ? text.toString() : text.append("  (").append(problem()).append(')').toString();
        }

        /** In a few lines, the name first. */
        public String details() {
            if (!entry.hasSummary())
                return title() + "\n" + problem();
            long minutes = (long) summary().playTime() / 60;
            return title() + "\n" + progress() + "\n" + date() + "\n"
                    + String.format(Locale.ROOT, "Played %d:%02d", minutes / 60, minutes % 60) + "\n" + problem();
        }

        private SaveSummary summary() { return entry.summary(); }

        private SavedValues values() { return summary().values(GreenhouseGame.NAMESPACE); }

        private String progress() {
            return "season " + values().getInt(GreenhouseGame.SEASON, 0) + ", "
                    + values().getInt(GreenhouseGame.COINS, 0) + " coins";
        }

        private String date() { return summary().date() == null ? "no date" : DATE.format(summary().date()); }

        // Null: read but undated, or not read yet
        private Instant instant() { return entry.hasSummary() ? summary().date() : null; }
    }

    // Those without date after the others
    private static final Comparator<Line> LAST_FIRST = Comparator
            .comparing(Line::instant, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(line -> -Number(line.slot()))
            .thenComparing(Line::slot);

    private final GameSaves saves;
    private SlotList list;
    // Those the lines were made from
    private List<SlotEntry> shown;
    private boolean done;
    // What was read before, shown until a slot is read again
    private final Map<String, SlotEntry> known = new HashMap<>();
    private List<Line> lines = List.of();
    // The greatest number met since the menu is open: a game deleted does not give its slot to another one
    private int lastNumber;
    private boolean named;
    // By the disk, since the last tick: the game deleted is still there
    private volatile boolean refused;

    /** Starts to read them; {@link #update} tells when there is something to show. */
    public GreenhouseGames(GameSaves saves) {
        this.saves = saves;
        read();
    }

    // The saves of the other scenes are not even opened
    private void read() {
        list = saves.readList(slot -> slot.startsWith(PREFIX));
        shown = null;
        done = false;
    }

    // 0 for a slot that has none
    private static int Number(String slot) {
        Matcher matcher = NUMBERED.matcher(slot);
        return matcher.matches() ? Integer.parseInt(matcher.group(1)) : 0;
    }

    /** At each tick: true when the lines, or what can be done, changed. The files are read by the workers. */
    public boolean update() {
        if (refused) {
            refused = false;
            read();
            // Nothing to go on with until then
            return true;
        }
        // Before the entries: they do not change after it
        boolean nowDone = list.isDone();
        List<SlotEntry> entries = list.entries();
        if (nowDone == done && entries == shown)
            return false;
        // The names are not known: what was shown before the deletion stays
        if (!nowDone && entries.isEmpty())
            return false;

        done = nowDone;
        shown = entries;
        named = true;
        List<Line> now = new ArrayList<>(entries.size());
        for (SlotEntry entry : entries) {
            lastNumber = Math.max(lastNumber, Number(entry.name()));
            if (entry.isReady())
                known.put(entry.name(), entry);
            now.add(new Line(known.getOrDefault(entry.name(), entry)));
        }
        now.sort(LAST_FIRST);
        lines = List.copyOf(now);
        return true;
    }

    /** The last written first, then those without date: damaged, or not read yet. */
    public List<Line> lines() { return lines; }

    public boolean isReading() { return !done; }

    /** Why there is no line: the folder can't be read; null when it can. */
    public IOException failure() { return done ? list.failure() : null; }

    // ---- What the player asks ----

    /** Once all are read: "Continue" would go on with another one before. */
    public boolean canContinue() { return done && list.latest().isPresent(); }

    /** The slot "Continue" plays. */
    public String latest() { return list.latest().orElseThrow().name(); }

    /** Plays a greenhouse, that the scene then opens; without save in the result, the menu stays. */
    public SaveResult play(String slot) throws IOException { return saves.load(slot); }

    /** False while the names of the slots are not known. */
    public boolean canCreate() { return named; }

    private int nextNumber() {
        int number = lastNumber + 1;
        // The folder could not be read
        while (saves.exists(PREFIX + number))
            ++number;
        return number;
    }

    /** The name proposed for a new one. */
    public String proposedTitle() { return "Greenhouse " + nextNumber(); }

    /** Plays a new greenhouse, not written yet, under this name: the one proposed if it is blank, cut if too long. */
    public void create(String title) {
        String given = title.trim();
        String name = given.isEmpty() ? proposedTitle() : given.substring(0, Math.min(MAX_TITLE, given.length()));
        int number = nextNumber();
        GreenhouseGame.Name(saves.create(PREFIX + number), name);
        lastNumber = number;
    }

    /** Once the player agreed. It leaves the lines at once; it comes back if the disk refuses. */
    public CompletableFuture<Void> delete(String slot) {
        CompletableFuture<Void> deleted = saves.delete(slot);
        known.remove(slot);
        List<Line> left = new ArrayList<>(lines);
        left.removeIf(line -> line.slot().equals(slot));
        lines = List.copyOf(left);
        read();
        return deleted.whenComplete((nothing, failure) -> {
            if (failure != null)
                refused = true;
        });
    }
}
