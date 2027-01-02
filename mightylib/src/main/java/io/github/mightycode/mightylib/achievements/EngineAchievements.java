package io.github.mightycode.mightylib.achievements;

import io.github.mightycode.mightylib.achievements.internal.AchievementsAccess;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * The achievements of the player of an engine (Engine.achievements), and its counters: read from the folder of the player
 * (achievements/, a file by namespace) before the window is open, and kept there whatever the save played. The game
 * unlocks an achievement, increases a counter or tells a fact; what this unlocks is written at once, then told to the
 * listeners (EngineRegistry.achievements). An achievement unlocked stays so. Main thread.
 */
public final class EngineAchievements {
    // Real seconds a counter changed waits at most before it is written
    private static final float COUNTERS_DELAY = 10;

    // Of the state given to a replay
    private static final String UNLOCKED = "unlocked";
    private static final String COUNTERS = "counters";
    private static final String SUSPENDED = "suspended";

    static {
        AchievementsAccess.setAchievements(new Access());
    }

    private static final class CounterState {
        final PlayerCounter counter;
        final AchievementFile file;
        // Those that wait for a value of it
        final List<AchievementState> awaiting = new ArrayList<>();
        long value;
        // Since the last write
        boolean changed;

        CounterState(PlayerCounter counter, AchievementFile file) {
            this.counter = counter;
            this.file = file;
        }

        String key() { return counter.identifier().path(); }
    }

    private static final class AchievementState {
        final Achievement achievement;
        final String plugin;
        final AchievementFile file;
        // Null unless it counts
        final CounterState counter;
        // Null until it is unlocked
        Instant unlockedAt;

        AchievementState(AchievementDeclaration declaration, AchievementFile file, CounterState counter) {
            achievement = declaration.achievement();
            plugin = declaration.plugin();
            this.file = file;
            this.counter = counter;
        }

        String key() { return achievement.identifier().path(); }

        boolean isGoalReached() { return counter != null && counter.value >= achievement.goal(); }
    }

    // What waits for a fact
    private static final class Waiting {
        final GameFact<?> fact;
        final List<CounterState> counters = new ArrayList<>();
        final List<AchievementState> achievements = new ArrayList<>();

        Waiting(GameFact<?> fact) { this.fact = fact; }
    }

    private final Engine engine;
    // A condition or a listener that throws stops the engine (EngineConfig.setStrictResources)
    private final boolean strict;
    private final Map<Identifier, CounterState> counters = new LinkedHashMap<>();
    private final Map<Identifier, AchievementState> achievements = new LinkedHashMap<>();
    private final Map<Identifier, Waiting> facts = new HashMap<>();
    // By plugin
    private final Map<String, List<Consumer<? super Achievement>>> listeners;
    private final List<Achievement> list;

    private boolean suspended;
    // The state is the one of a replay: neither told nor written
    private boolean replaying;
    // Real seconds since the first change of a counter not written
    private float unwrittenSeconds;
    private boolean unwritten;

    // Unlocked, the listeners not told yet
    private final Deque<Achievement> untold = new ArrayDeque<>();
    // A fact is evaluated or the listeners are called: what they unlock is told after, in order
    private boolean busy;
    // The first failure of a condition or of a listener in strict mode, thrown once all are called
    private RuntimeException failure;

    private EngineAchievements(Engine engine, List<AchievementDeclaration> declarations, List<PlayerCounter> counters,
                               Map<String, List<Consumer<? super Achievement>>> listeners, PlayerData playerData,
                               boolean strict) {
        this.engine = engine;
        this.strict = strict;
        this.listeners = listeners;

        Map<String, AchievementFile> files = new HashMap<>();
        for (PlayerCounter counter : counters)
            this.counters.put(counter.identifier(), new CounterState(counter, File(files, playerData,
                    counter.identifier())));
        List<Achievement> registered = new ArrayList<>(declarations.size());
        for (AchievementDeclaration declaration : declarations) {
            Achievement achievement = declaration.achievement();
            // Declared: checked by the registry
            CounterState counter = achievement.counter().map(each -> this.counters.get(each.identifier())).orElse(null);
            AchievementState state = new AchievementState(declaration, File(files, playerData,
                    achievement.identifier()), counter);
            achievements.put(achievement.identifier(), state);
            if (counter != null)
                counter.awaiting.add(state);
            if (achievement.awaited() != null)
                waiting(achievement.awaited()).achievements.add(state);
            registered.add(achievement);
        }
        for (CounterState counter : this.counters.values()) {
            if (counter.counter.counted() != null)
                waiting(counter.counter.counted()).counters.add(counter);
        }
        list = List.copyOf(registered);

        takeFormerEntries(files, playerData);
        for (CounterState counter : this.counters.values())
            counter.value = counter.file.counter(counter.key());
        for (AchievementState state : achievements.values())
            state.unlockedAt = state.file.unlockedAt(state.key());
    }

    private Waiting waiting(FactCondition<?> condition) {
        return facts.computeIfAbsent(condition.fact.identifier(), key -> new Waiting(condition.fact));
    }

    // Read when it is first needed
    private static AchievementFile File(Map<String, AchievementFile> files, PlayerData playerData,
                                        Identifier identifier) {
        return files.computeIfAbsent(identifier.namespace(), name -> new AchievementFile(playerData, name));
    }

    // ---- Former identifiers ----

    // An entry kept under a former identifier, taken by the present one
    private static final class Move {
        final AchievementFile from;
        final AchievementFile to;
        final boolean ofCounters;
        final String key;

        Move(AchievementFile from, AchievementFile to, boolean ofCounters, String key) {
            this.from = from;
            this.to = to;
            this.ofCounters = ofCounters;
            this.key = key;
        }

        void remove() { from.entries(ofCounters).remove(key); }
    }

    // All are copied before one is removed: several may come from the same one
    private void takeFormerEntries(Map<String, AchievementFile> files, PlayerData playerData) {
        List<Move> moves = new ArrayList<>();
        for (CounterState counter : counters.values())
            for (Identifier former : counter.counter.formerIdentifiers())
                takeFormer(moves, counter.counter.identifier(), former, counters.containsKey(former),
                        File(files, playerData, former), counter.file, true);
        for (AchievementState state : achievements.values())
            for (Identifier former : state.achievement.formerIdentifiers())
                takeFormer(moves, state.achievement.identifier(), former, achievements.containsKey(former),
                        File(files, playerData, former), state.file, false);

        Set<AchievementFile> changed = new LinkedHashSet<>();
        for (Move move : moves) {
            changed.add(move.to);
            if (move.from == move.to)
                move.remove();
        }
        changed.forEach(AchievementFile::write);
        // Left in another file until the one that takes it is on the disk: never lost, taken again at the next run
        for (Move move : moves) {
            if (move.from == move.to)
                continue;
            CompletableFuture<Void> ignored = move.to.written().thenRun(() -> engine.mainThread().execute(() -> {
                move.remove();
                move.from.write();
            }));
        }
    }

    private static void takeFormer(List<Move> moves, Identifier identifier, Identifier former, boolean isDeclared,
                                   AchievementFile from, AchievementFile to, boolean ofCounters) {
        if (isDeclared) {
            Logger.Error(Logger.CATEGORY_CONFIG, "Achievements: " + identifier + " can't take what was kept for "
                    + former + ", which is still declared");
            return;
        }
        Object entry = from.entries(ofCounters).opt(former.path());
        if (entry == null || to.isLocked())
            return;
        if (!to.entries(ofCounters).has(identifier.path()))
            to.entries(ofCounters).put(identifier.path(), entry);
        moves.add(new Move(from, to, ofCounters, former.path()));
    }

    // ---- What the game does ----

    /**
     * Unlocks the achievement, whatever it waits for: kept at once, then told to the listeners. Nothing if the player
     * has it already, or while the achievements are suspended. From a listener, it is told after the one in progress.
     * @throws IllegalStateException if no plugin registered it
     */
    public void unlock(Achievement achievement) {
        AchievementState state = state(achievement);
        if (suspended)
            return;
        unlock(state);
        tellUnlocked();
    }

    /**
     * Increases the counter, which stays at {@code Long.MAX_VALUE} at most, then unlocks the achievements whose goal is
     * reached. Written with the next achievement, at the change of scene, or after a few seconds. Nothing while the
     * achievements are suspended.
     * @throws IllegalArgumentException for a negative number
     * @throws IllegalStateException    if no plugin declared the counter
     */
    public void add(PlayerCounter counter, long number) {
        CounterState state = state(counter);
        if (number < 0)
            throw new IllegalArgumentException("The counter " + counter + " only grows: " + number);
        if (suspended)
            return;
        increase(state, number);
        tellUnlocked();
    }

    /**
     * Gives the counter this value if it is greater than its own: a record, a number of different things the game
     * counts itself. As {@link #add} otherwise.
     * @throws IllegalStateException if no plugin declared the counter
     */
    public void raise(PlayerCounter counter, long value) {
        CounterState state = state(counter);
        if (suspended)
            return;
        setValue(state, Math.max(state.value, value));
        tellUnlocked();
    }

    /**
     * Tells a fact, where it happens in the game: the counters that count it increase, then the achievements whose
     * condition holds are unlocked. Nothing while the achievements are suspended, and nearly free for a fact nothing
     * waits for. A condition that throws is reported, the others are called; in strict mode
     * (EngineConfig.setStrictResources) the exception is thrown again after.
     *
     * @param context the circumstances, that the conditions read; not kept
     * @throws IllegalArgumentException if an achievement waits for this fact with an object of another class
     */
    public <T> void tell(GameFact<T> fact, T context) {
        checkMainThread();
        Objects.requireNonNull(context, "context");
        Waiting waiting = facts.get(fact.identifier());
        if (waiting == null || suspended)
            return;
        if (!waiting.fact.type().isInstance(context))
            throw new IllegalArgumentException("The fact " + fact + " is told with a "
                    + waiting.fact.type().getSimpleName() + ", not a " + context.getClass().getSimpleName());

        boolean nested = busy;
        busy = true;
        try {
            for (CounterState counter : waiting.counters) {
                if (holds(counter.counter.counted(), context, counter.counter))
                    increase(counter, 1);
            }
            for (AchievementState state : waiting.achievements) {
                if (state.unlockedAt == null && holds(state.achievement.awaited(), context, state.achievement))
                    unlock(state);
            }
        } finally {
            busy = nested;
        }
        tellUnlocked();
    }

    private boolean holds(FactCondition<?> condition, Object context, Object owner) {
        try {
            return condition.test(context);
        } catch (RuntimeException e) {
            report("The condition of " + owner + " on the fact " + condition.fact + " failed", e);
            return false;
        }
    }

    private void report(String message, RuntimeException e) {
        Logger.LogException(message, e);
        if (strict && failure == null)
            failure = e;
    }

    private void increase(CounterState state, long number) {
        setValue(state, number > Long.MAX_VALUE - state.value ? Long.MAX_VALUE : state.value + number);
    }

    private void setValue(CounterState state, long value) {
        if (value == state.value)
            return;
        state.value = value;
        if (!replaying) {
            state.changed = true;
            unwritten = true;
        }
        for (AchievementState each : state.awaiting) {
            if (each.isGoalReached())
                unlock(each);
        }
    }

    // Kept, not told yet
    private void unlock(AchievementState state) {
        if (state.unlockedAt != null)
            return;
        state.unlockedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        if (replaying)
            return;
        state.file.setUnlocked(state.key(), state.unlockedAt);
        write(state.file);
        untold.add(state.achievement);
        Logger.Info(Logger.CATEGORY_ENGINE, "Achievement unlocked: " + state.achievement);
    }

    // Nothing from a condition or a listener: the call that runs them goes on with the queue
    private void tellUnlocked() {
        if (busy)
            return;
        busy = true;
        try {
            for (Achievement next = untold.poll(); next != null; next = untold.poll())
                tellListeners(next);
        } finally {
            busy = false;
        }
        RuntimeException thrown = failure;
        failure = null;
        if (thrown != null)
            throw thrown;
    }

    private void tellListeners(Achievement achievement) {
        try {
            if (engine.hasService(EngineServices.ACHIEVEMENT_NOTICES))
                engine.service(EngineServices.ACHIEVEMENT_NOTICES).show(achievement);
        } catch (RuntimeException e) {
            report("The notice of the achievement " + achievement + " failed", e);
        }
        listeners.forEach((plugin, ofPlugin) -> {
            for (Consumer<? super Achievement> listener : ofPlugin) {
                try {
                    listener.accept(achievement);
                } catch (RuntimeException e) {
                    report("The listener of the plugin " + plugin + " failed for the achievement " + achievement, e);
                }
            }
        });
    }

    // ---- What the player has ----

    /**
     * The player has it.
     * @throws IllegalStateException if no plugin registered it
     */
    public boolean isUnlocked(Achievement achievement) { return state(achievement).unlockedAt != null; }

    /**
     * When the player got it, to the second; empty until then.
     * @throws IllegalStateException if no plugin registered it
     */
    public Optional<Instant> unlockedAt(Achievement achievement) {
        return Optional.ofNullable(state(achievement).unlockedAt);
    }

    /**
     * From 0 when nothing was counted to 1 when the player has it. 0 or 1 for an achievement without counter.
     * @throws IllegalStateException if no plugin registered it
     */
    public float progress(Achievement achievement) {
        AchievementState state = state(achievement);
        if (state.unlockedAt != null)
            return 1;
        return state.counter == null ? 0
                : (float) Math.min(1, (double) state.counter.value / state.achievement.goal());
    }

    /**
     * What was counted for the player, 0 at first.
     * @throws IllegalStateException if no plugin declared it
     */
    public long value(PlayerCounter counter) { return state(counter).value; }

    /**
     * Every achievement as the plugins left it, in the order of the registrations; the hidden ones are among them. A
     * platform reads it at the start to send what the player already has.
     */
    public List<Achievement> list() { return list; }

    // ---- Suspension ----

    /**
     * Suspended, the achievements ignore {@link #unlock}, {@link #add}, {@link #raise} and {@link #tell}, which are
     * lost and not delayed: a training, a game played with cheats. False at the start of the engine, kept from a scene
     * to the next.
     */
    public void setSuspended(boolean suspended) {
        checkMainThread();
        this.suspended = suspended;
    }

    public boolean isSuspended() { return suspended; }

    // ---- Files ----

    private void tick(float realSeconds) {
        if (!unwritten || replaying)
            return;
        unwrittenSeconds += realSeconds;
        if (unwrittenSeconds >= COUNTERS_DELAY)
            writeCounters();
    }

    private void writeCounters() {
        if (!unwritten || replaying)
            return;
        Set<AchievementFile> changed = new LinkedHashSet<>();
        for (CounterState counter : counters.values()) {
            if (counter.changed)
                changed.add(counter.file);
        }
        changed.forEach(this::write);
        unwritten = false;
        unwrittenSeconds = 0;
    }

    // With the counters of the same file
    private void write(AchievementFile file) {
        for (CounterState counter : counters.values()) {
            if (counter.changed && counter.file == file) {
                counter.file.setCounter(counter.key(), counter.value);
                counter.changed = false;
            }
        }
        file.write();
    }

    // ---- Replays ----

    private JSONObject state() {
        JSONObject unlocked = new JSONObject();
        for (AchievementState state : achievements.values()) {
            if (state.unlockedAt != null)
                unlocked.put(state.achievement.toString(), state.unlockedAt.toString());
        }
        JSONObject counted = new JSONObject();
        for (CounterState counter : counters.values()) {
            if (counter.value != 0)
                counted.put(counter.counter.toString(), counter.value);
        }
        return new JSONObject().put(UNLOCKED, unlocked).put(COUNTERS, counted).put(SUSPENDED, suspended);
    }

    // What is not declared any more, or unreadable, is left aside
    private void setState(JSONObject state) {
        JSONObject unlocked = state.optJSONObject(UNLOCKED, new JSONObject());
        for (AchievementState each : achievements.values())
            each.unlockedAt = AchievementFile.Date(unlocked.opt(each.achievement.toString()));
        JSONObject counted = state.optJSONObject(COUNTERS, new JSONObject());
        for (CounterState counter : counters.values())
            counter.value = Math.max(0, AchievementFile.Count(counted.opt(counter.counter.toString())));
        suspended = state.optBoolean(SUSPENDED);
    }

    // ---- States ----

    private AchievementState state(Achievement achievement) {
        checkMainThread();
        AchievementState state = achievements.get(achievement.identifier());
        if (state == null)
            throw new IllegalStateException("No achievement " + achievement
                    + ": a plugin registers it in IPlugin.register (registry.achievements())");
        return state;
    }

    private CounterState state(PlayerCounter counter) {
        checkMainThread();
        CounterState state = counters.get(counter.identifier());
        if (state == null)
            throw new IllegalStateException("No counter " + counter + ": a plugin declares it in IPlugin.register, "
                    + "with an achievement or alone (registry.achievements().counter)");
        return state;
    }

    private void checkMainThread() {
        if (!engine.mainThread().isCurrent())
            throw new IllegalStateException("The achievements are read and changed on the main thread of their engine");
    }

    // The engine, by AchievementsAccess
    private static final class Access implements AchievementsAccess.IAchievementsAccess {
        @Override
        public EngineAchievements create(Engine engine, List<AchievementDeclaration> declarations,
                                         List<PlayerCounter> counters,
                                         Map<String, List<Consumer<? super Achievement>>> listeners,
                                         PlayerData playerData, boolean strict) {
            return new EngineAchievements(engine, declarations, counters, listeners, playerData, strict);
        }

        @Override
        public void start(EngineAchievements achievements) {
            for (AchievementState state : achievements.achievements.values()) {
                if (state.isGoalReached())
                    achievements.unlock(state);
            }
            achievements.tellUnlocked();
        }

        @Override
        public void tick(EngineAchievements achievements, float realSeconds) { achievements.tick(realSeconds); }

        @Override
        public void writeCounters(EngineAchievements achievements) { achievements.writeCounters(); }

        @Override
        public JSONObject state(EngineAchievements achievements) { return achievements.state(); }

        @Override
        public JSONObject replace(EngineAchievements achievements, JSONObject recorded) {
            achievements.writeCounters();
            JSONObject real = achievements.state();
            achievements.replaying = true;
            achievements.setState(recorded == null ? new JSONObject() : recorded);
            return real;
        }

        @Override
        public void restore(EngineAchievements achievements, JSONObject real) {
            achievements.setState(real);
            achievements.replaying = false;
        }

        @Override
        public List<PlayerCounter> counters(EngineAchievements achievements) {
            List<PlayerCounter> result = new ArrayList<>();
            for (CounterState counter : achievements.counters.values())
                result.add(counter.counter);
            return result;
        }

        @Override
        public String plugin(EngineAchievements achievements, Achievement achievement) {
            return achievements.state(achievement).plugin;
        }

        @Override
        public void reset(EngineAchievements achievements, Achievement achievement) {
            AchievementState state = achievements.state(achievement);
            state.unlockedAt = null;
            if (achievements.replaying)
                return;
            state.file.setUnlocked(state.key(), null);
            achievements.write(state.file);
        }

        @Override
        public void reset(EngineAchievements achievements, PlayerCounter counter) {
            CounterState state = achievements.state(counter);
            state.value = 0;
            if (achievements.replaying)
                return;
            state.changed = true;
            achievements.write(state.file);
        }
    }
}
