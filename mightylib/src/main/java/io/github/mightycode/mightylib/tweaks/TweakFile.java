package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

// The values changed by one engine in debug mode, kept in tweaks.txt of its player folder so that they can be reported
// in the code: one line by value that differs from the default of the code,
//   historia:player.speed = 13.5   # default 15, Player.java:42 (com.example.Player)
// rewritten at each change (workers, last version only). Read at the start of the engine: each value is applied to its
// tweak, at once when it is declared, else at its declaration (a global declared later, a tweak of a group created
// later); a value equal to the default of the code (reported) leaves the file. A line unreadable or refused stays in
// the file (WARNING). Any thread
final class TweakFile {
    static final String PATH = "tweaks.txt";
    private static final String HEADER = "# Tweaked values (debug mode): one line by value that differs from the default "
            + "of the code.\n# Report each value in the code at the place given: its line goes away at the next start.\n";
    // ASCII: read the same in any console, whatever its code page
    private static final String SEPARATOR = ", ";
    private static final Pattern INSTANCE_ID = Pattern.compile("[a-z0-9_-]+(#[0-9]+)?(\\.[a-z0-9_-]+)+");

    private final Engine engine;
    private final PlayerData playerData;
    // By identifier, in the order of the file then of the changes; an unreadable line under a key of its own
    private final Map<String, Entry> entries = new LinkedHashMap<>();

    private static final class Entry {
        final String id;
        // The value as text, a string decoded from its quotes
        final String value;
        // The line as written: kept as it is while not applied
        final String line;
        // Read from the file and not applied yet (its tweak not declared yet)
        boolean pending;
        // Refused once (unreadable, value refused): reported, kept as it is
        boolean refused;

        Entry(String id, String value, String line, boolean pending) {
            this.id = id;
            this.value = value;
            this.line = line;
            this.pending = pending;
        }
    }

    private TweakFile(Engine engine, PlayerData playerData) {
        this.engine = engine;
        this.playerData = playerData;
    }

    // ---- Start and end ----

    // Reads the file of the player folder of the engine (debug mode) and applies the values of the tweaks declared
    static TweakFile Open(Engine engine, PlayerData playerData) {
        TweakFile file = new TweakFile(engine, playerData);
        Optional<String> content;
        try {
            content = playerData.readString(PATH);
        } catch (IOException e) {
            Logger.Warn(Logger.CATEGORY_TWEAKS, PATH + " can't be read, the tweaked values start from the code: " + e);
            content = Optional.empty();
        }
        content.ifPresent(file::read);
        EngineTweaks.of(engine).setFile(file);
        TweakRegistry.Attach(file);

        synchronized (file) {
            if (!file.entries.isEmpty())
                Logger.Info(Logger.CATEGORY_TWEAKS, file.startReport());
        }
        return file;
    }

    // At the shutdown of the engine: the values never declared during the run stay in the file, reported as an INFO (a
    // value of a scene not visited, of an object not created, is normal: not a problem)
    void close() {
        TweakRegistry.Detach(this);
        EngineTweaks.of(engine).setFile(null);
        List<String> never = new ArrayList<>();
        synchronized (this) {
            for (Entry entry : entries.values()) {
                if (entry.pending && !entry.refused)
                    never.add(entry.id);
            }
        }
        if (!never.isEmpty())
            Logger.Info(Logger.CATEGORY_TWEAKS, PATH + ": " + String.join(", ", never) + (never.size() == 1 ? " was"
                    : " were") + " not declared during this run (scene not visited, or unknown identifier), kept in "
                    + "the file");
    }

    private String startReport() {
        List<String> applied = new ArrayList<>();
        List<String> waiting = new ArrayList<>();
        for (Entry entry : entries.values()) {
            if (entry.refused)
                continue;
            if (entry.pending)
                waiting.add(entry.id);
            else
                applied.add(entry.id + " = " + entry.value);
        }
        StringBuilder report = new StringBuilder(PATH).append(": ");
        report.append(applied.isEmpty() ? "no value applied" : "applied " + String.join(", ", applied));
        if (!waiting.isEmpty())
            report.append("; waiting for their declaration: ").append(String.join(", ", waiting));
        return report.toString();
    }

    // ---- Reading ----

    private synchronized void read(String content) {
        int number = 0;
        for (String line : content.split("\r?\n")) {
            ++number;
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#"))
                continue;

            Entry entry = parseLine(line, number);
            if (entry.refused) {
                entries.put("\u0000" + number, entry);
                continue;
            }
            if (entries.containsKey(entry.id))
                Logger.Warn(Logger.CATEGORY_TWEAKS, PATH + " line " + number + ": " + entry.id
                        + " is written twice, the last line is kept");
            entries.remove(entry.id);
            entries.put(entry.id, entry);
        }
    }

    private static Entry parseLine(String line, int number) {
        int equal = line.indexOf('=');
        String id = equal < 0 ? "" : line.substring(0, equal).trim();
        if (equal < 0 || !isTweakId(id))
            return refusedLine(line, number, "expected identifier = value");

        String rest = line.substring(equal + 1).trim();
        String value;
        if (rest.startsWith("\"")) {
            try {
                Object decoded = new JSONTokener(rest).nextValue();
                if (!(decoded instanceof String))
                    return refusedLine(line, number, "unreadable text");
                value = (String) decoded;
            } catch (JSONException e) {
                return refusedLine(line, number, "unreadable text: " + e.getMessage());
            }
        } else {
            value = withoutComment(rest);
        }
        return new Entry(id, value, line, true);
    }

    // The value before its comment: a # after a space (a color #rrggbb starts the value)
    private static String withoutComment(String rest) {
        for (int i = 1; i < rest.length(); ++i) {
            if (rest.charAt(i) == '#' && Character.isWhitespace(rest.charAt(i - 1)))
                return rest.substring(0, i).trim();
        }
        return rest.trim();
    }

    private static boolean isTweakId(String id) {
        if (id.indexOf(':') < 0)
            return INSTANCE_ID.matcher(id).matches();
        try {
            return Identifier.parse(id).toString().equals(id);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static Entry refusedLine(String line, int number, String reason) {
        Logger.Warn(Logger.CATEGORY_TWEAKS, PATH + " line " + number + " ignored (" + reason + "), kept in the "
                + "file: " + line);
        Entry entry = new Entry("line " + number, "", line, false);
        entry.refused = true;
        return entry;
    }

    // ---- Values ----

    /**
     * Applies the value of the file to the tweak just declared (or declared before the file was read): a global for
     * this engine, a tweak of a group of this engine for its object. Nothing without value in the file.
     * The listeners are not called (the caller holds locks): at the start, the caller calls them once its locks are
     * released; at the declaration, the tweak has none yet.
     * @param declared true at the declaration of the tweak (reported by a line), false at the start (reported together)
     * @return true when a value was applied
     */
    synchronized boolean apply(Tweak<?> tweak, boolean declared) {
        Entry entry = entries.get(tweak.id());
        if (entry == null || entry.refused)
            return false;

        TweakValue value;
        try {
            value = tweak.parse(tweak.type() == ETweakType.STRING ? entry.value : entry.value.trim());
        } catch (IllegalArgumentException e) {
            entry.refused = true;
            Logger.Warn(Logger.CATEGORY_TWEAKS, PATH + ": the value of " + tweak.id() + " is refused (" + e.getMessage()
                    + "), kept in the file");
            return false;
        }

        if (value.sameAs(tweak.defaultValue)) {
            entries.remove(tweak.id());
            Logger.Info(Logger.CATEGORY_TWEAKS, PATH + ": " + tweak.id() + " = " + tweak.format(value)
                    + " is the default of the code (reported): its line is removed");
            write();
            return false;
        }

        tweak.applyFor(engine, value);
        boolean wasPending = entry.pending;
        entries.put(tweak.id(), new Entry(tweak.id(), tweak.format(value), lineOf(tweak, value), false));
        if (declared && wasPending)
            Logger.Info(Logger.CATEGORY_TWEAKS, PATH + ": applied " + tweak.id() + " = " + tweak.format(value));
        return true;
    }

    // New bounds of the tweak (range, after its declaration): a value applied from the file and now out of them is
    // refused as at the start (WARNING, line kept), the tweak back to its default for this engine. The listeners are
    // not called: the tweak is still being declared
    synchronized void recheck(Tweak<?> tweak) {
        Entry entry = entries.get(tweak.id());
        if (entry == null || entry.refused || entry.pending)
            return;
        try {
            tweak.parse(tweak.type() == ETweakType.STRING ? entry.value : entry.value.trim());
        } catch (IllegalArgumentException e) {
            entry.refused = true;
            Logger.Warn(Logger.CATEGORY_TWEAKS, PATH + ": the value of " + tweak.id() + " is refused (" + e.getMessage()
                    + "), kept in the file");
            tweak.applyFor(engine, tweak.defaultValue);
        }
    }

    // After a change of a value of the engine, on its thread: its line follows the value
    synchronized void changed(Tweak<?> tweak) {
        if (tweak.isChanged()) {
            TweakValue value = tweak.current();
            entries.put(tweak.id(), new Entry(tweak.id(), tweak.format(value), lineOf(tweak, value), false));
        } else if (entries.remove(tweak.id()) == null) {
            return;
        }
        write();
    }

    private static String lineOf(Tweak<?> tweak, TweakValue value) {
        String text = tweak.type() == ETweakType.STRING ? JSONObject.quote(value.text) : tweak.format(value);
        String defaultText = tweak.type() == ETweakType.STRING ? JSONObject.quote(tweak.defaultValue.text)
                : tweak.format(tweak.defaultValue);
        return tweak.id() + " = " + text + "   # default " + defaultText
                + (tweak.site() != null ? SEPARATOR + tweak.site() : "");
    }

    // The content of the file: the header and a line by value, empty without value
    synchronized String text() {
        if (entries.isEmpty())
            return "";
        StringBuilder text = new StringBuilder(HEADER);
        for (Entry entry : entries.values())
            text.append(entry.line).append('\n');
        return text.toString();
    }

    synchronized int size() {
        return entries.size();
    }

    String path() {
        return playerData.resolve(PATH).toString();
    }

    private void write() {
        String text = text();
        // A failure is reported by the data of the player (WARNING): nothing to wait for here
        CompletableFuture<Void> ignored = text.isEmpty() ? playerData.delete(PATH) : playerData.write(PATH, text);
    }

    Engine engine() {
        return engine;
    }
}
