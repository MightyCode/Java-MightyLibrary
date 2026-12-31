package io.github.mightycode.mightylib.options;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.options.internal.OptionsAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.OptionsSection;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.IdentifierNames;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The values of the options of an engine (Engine.options): the ones the player changed, read from the folder of the
 * player before the window is open, and the defaults of the others. A change is kept at once: options/player and
 * options/machine hold a file by namespace, with the values that differ from their default only. A change of an option
 * to confirm ({@link Option#toConfirm}) is applied but kept only by {@link #confirm}: {@link #revert}, called by the
 * engine after a delay, gives the confirmed values back. The values are read from any thread, changed on the main
 * thread.
 */
public final class EngineOptions implements IOptionValues {
    /** The real seconds given to confirm a change ({@link #setConfirmationSeconds}). */
    public static final float DEFAULT_CONFIRMATION_SECONDS = 15;

    static {
        OptionsAccess.setOptions(new Access());
    }

    // An option of the engine and its value
    private static final class State<T> {
        final Option<T> option;
        final OptionFile file;
        // Null without effect
        private final IOptionEffect<? super T> effect;
        // The effect had its first call (start of the engine): the next ones follow the changes
        boolean started;
        // Read from the file but not looked for yet in the choices of the machine (CheckChoice)
        boolean unchecked;
        // The effect runs: it can't change its own option
        private boolean applying;
        // Boxed once: read without allocation nor lock
        volatile T value;
        // The value to come back to, of a change not confirmed yet; null when nothing waits
        T confirmed;

        State(OptionDeclaration<T> declaration, OptionFile file) {
            option = declaration.option();
            effect = declaration.effect();
            this.file = file;
            value = option.defaultValue();
        }

        String key() { return option.identifier().path(); }

        void apply(Engine engine) {
            started = true;
            if (effect == null)
                return;
            applying = true;
            try {
                effect.apply(engine, value);
            } finally {
                applying = false;
            }
        }

        void checkNotApplying() {
            if (applying)
                throw new IllegalStateException("The effect of the option " + option + " can't change it");
        }
    }

    private final Engine engine;
    // An effect that throws stops the engine (EngineConfig.setStrictResources)
    private final boolean strict;
    // Fixed once built: read without lock
    private final Map<Identifier, State<?>> states = new LinkedHashMap<>();
    private final List<Option<?>> options;
    // The same ones as their page shows them, and the pages
    private final List<Option<?>> shown;
    private final List<String> pages;
    private final AtomicInteger version = new AtomicInteger();

    // The effects had their first round: a change before it (a service, a plugin) is not one the player looks at
    private boolean effectsCalled;
    private float confirmationSeconds = DEFAULT_CONFIRMATION_SECONDS;
    // Real seconds before the changes to confirm are undone, 0 when none waits
    private volatile float confirmationTimeLeft;
    // The next tick lasts as long as the change itself (seconds for a video mode): not taken from the delay
    private boolean delayRestarted;

    private EngineOptions(Engine engine, List<OptionDeclaration<?>> declarations, List<Identifier> order,
                          List<String> firstPages, PlayerData playerData, boolean strict,
                          List<Option<?>> forgotten) {
        this.engine = engine;
        this.strict = strict;
        OptionFiles files = new OptionFiles(playerData);
        List<Option<?>> list = new ArrayList<>(declarations.size());
        for (OptionDeclaration<?> declaration : declarations) {
            Option<?> option = declaration.option();
            OptionFile file = forgotten.contains(option) ? OptionFile.Forgotten()
                    : files.of(option.scope(), option.identifier());
            states.put(option.identifier(), new State<>(declaration, file));
            list.add(option);
        }
        takeFormerValues(files, forgotten);
        for (State<?> state : states.values())
            Read(state);
        options = List.copyOf(list);
        List<Option<?>> ordered = new ArrayList<>(list.size());
        for (Identifier identifier : order)
            ordered.add(states.get(identifier).option);
        shown = ByHeading(ordered);
        pages = Pages(options, firstPages);
    }

    // One file by scope and by namespace, read when it is first needed
    private static final class OptionFiles {
        private final PlayerData playerData;
        private final Map<String, OptionFile> files = new HashMap<>();

        OptionFiles(PlayerData playerData) { this.playerData = playerData; }

        OptionFile of(EOptionScope scope, Identifier identifier) {
            return files.computeIfAbsent(scope.folder + identifier.namespace(),
                    key -> new OptionFile(playerData, scope, identifier.namespace()));
        }
    }

    // The values kept under a former identifier (Option.formerly) go under the present one, as the file holds them.
    // All are copied before one is removed: several options may come from the same one
    private void takeFormerValues(OptionFiles files, List<Option<?>> forgotten) {
        List<Runnable> removals = new ArrayList<>();
        for (State<?> state : states.values()) {
            if (forgotten.contains(state.option))
                continue;
            for (Identifier former : state.option.formerIdentifiers()) {
                if (states.containsKey(former)) {
                    Logger.Error(Logger.CATEGORY_CONFIG, "The option " + state.option + " can't take the value of "
                            + former + ", which is still an option");
                    continue;
                }
                OptionFile from = files.of(state.option.scope(), former);
                Object json = from.get(former.path());
                if (json == null)
                    continue;
                if (state.file.get(state.key()) == null)
                    state.file.set(state.key(), json);
                removals.add(() -> removeFormer(from, former.path(), state.file));
            }
        }
        removals.forEach(Runnable::run);
    }

    // Left in another file until the one that takes its value is on the disk: never lost, taken again at the next run
    private void removeFormer(OptionFile from, String key, OptionFile to) {
        if (from == to) {
            from.set(key, null);
            return;
        }
        CompletableFuture<Void> ignored = to.written()
                .thenRun(() -> engine.mainThread().execute(() -> from.set(key, null)));
    }

    // In each page, those without heading then the ones of each heading, where the first of them was
    private static List<Option<?>> ByHeading(List<Option<?>> ordered) {
        Map<String, Map<String, List<Option<?>>>> byPage = new LinkedHashMap<>();
        for (Option<?> option : ordered)
            byPage.computeIfAbsent(option.page(), page -> {
                Map<String, List<Option<?>>> headings = new LinkedHashMap<>();
                headings.put("", new ArrayList<>());
                return headings;
            }).computeIfAbsent(option.heading(), heading -> new ArrayList<>()).add(option);

        List<Option<?>> result = new ArrayList<>(ordered.size());
        for (Map<String, List<Option<?>>> headings : byPage.values())
            headings.values().forEach(result::addAll);
        return List.copyOf(result);
    }

    // The first ones, then those of the other options
    private static List<String> Pages(List<Option<?>> options, List<String> firstPages) {
        Set<String> all = new LinkedHashSet<>();
        for (Option<?> option : options)
            all.add(option.page());

        Set<String> ordered = new LinkedHashSet<>();
        for (String page : firstPages) {
            if (all.contains(page))
                ordered.add(page);
            else
                Logger.Warn(Logger.CATEGORY_CONFIG, "Pages of the options: no option in the page \"" + page
                        + "\", one of " + all);
        }
        ordered.addAll(all);
        return List.copyOf(ordered);
    }

    // The value of the file; one that is not allowed leaves the default, and stays in the file until the next change
    private static <T> void Read(State<T> state) {
        Object json = state.file.get(state.key());
        if (json == null)
            return;

        OptionType<T> type = state.option.type();
        try {
            T read = type.read(json);
            // The screens and the devices are not known before the window: checked before the first effects
            if (type instanceof ChoiceType && ((ChoiceType<T>) type).isDynamic()) {
                state.value = read;
                state.unchecked = true;
            } else {
                // Nothing depends on the other options here
                Allow(state, read, IOptionValues.DEFAULTS);
            }
        } catch (RuntimeException e) {
            Refuse(state, e);
        }
    }

    private static <T> void Allow(State<T> state, T read, IOptionValues values) {
        T defaultValue = state.option.defaultValue();
        T allowed = read.equals(defaultValue) ? read : state.option.type().constrain(read, values);
        state.value = allowed == null ? defaultValue : allowed;
        if (allowed == null)
            Logger.Info(Logger.CATEGORY_CONFIG, "The option " + state.option + " is kept at "
                    + state.file.get(state.key()) + ", absent from its choices now: "
                    + state.option.type().format(defaultValue) + " used");
    }

    // The type, or the function of the choices, may be one of the game
    private static <T> void Refuse(State<T> state, RuntimeException e) {
        state.value = state.option.defaultValue();
        Logger.Warn(Logger.CATEGORY_CONFIG, "The value of the option " + state.option + " in " + state.file.path()
                + " is refused (" + e.getMessage() + "): " + state.option.type().format(state.value) + " used");
    }

    // The value of the file against the choices of the machine, once its window is open
    private <T> void checkChoice(State<T> state) {
        if (!state.unchecked)
            return;
        state.unchecked = false;
        T read = state.value;
        try {
            Allow(state, read, this);
        } catch (RuntimeException e) {
            Refuse(state, e);
        }
        if (!read.equals(state.value))
            version.incrementAndGet();
    }

    // ---- Values ----

    /**
     * The value of the option now. Any thread, no allocation.
     * @throws IllegalArgumentException if no plugin registered it
     */
    @Override
    public <T> T get(Option<T> option) {
        return state(option).value;
    }

    /**
     * Changes the option and keeps the value for the next runs: the nearest value allowed (bounds, step). Its effect is
     * called if the value changes. An option to confirm ({@link Option#toConfirm}) is kept by {@link #confirm} only, and
     * its change starts the delay again. Main thread.
     * @throws IllegalArgumentException if no plugin registered the option, or the value is not one of its choices
     * @throws IllegalStateException    from the effect of this option
     */
    public <T> void set(Option<T> option, T value) {
        checkMainThread();
        State<T> state = state(option);
        if (change(state, Allowed(state.option, value, this)))
            applyEffects(List.of(state));
    }

    // The nearest value the registered option allows with these values of the others
    static <T> T Allowed(Option<T> option, T value, IOptionValues values) {
        Objects.requireNonNull(value, "value");
        T allowed = value.equals(option.defaultValue()) ? value : option.type().constrain(value, values);
        if (allowed == null)
            throw new IllegalArgumentException("The option " + option + " does not allow " + value + ": "
                    + option.type().allowed(values));
        return allowed;
    }

    /**
     * Values to choose without changing anything, then to apply together ({@link OptionDraft#apply}): a screen of
     * options does it for those that change the display. Empty at first. Main thread.
     */
    public OptionDraft draft() {
        checkMainThread();
        return new OptionDraft(this);
    }

    // By OptionDraft: values already allowed, of the class of their option
    void setAll(Map<Option<?>, Object> values) {
        List<State<?>> changed = new ArrayList<>();
        for (Map.Entry<Option<?>, Object> entry : values.entrySet()) {
            State<?> state = state(entry.getKey());
            if (changeTo(state, entry.getValue()))
                changed.add(state);
        }
        applyEffects(changed);
    }

    private <T> boolean changeTo(State<T> state, Object value) {
        return change(state, state.option.type().valueClass().cast(value));
    }

    // Before the first change of several
    void checkNotApplying(Collection<Option<?>> toChange) {
        for (Option<?> option : toChange)
            state(option).checkNotApplying();
    }

    /**
     * Gives the option its default back and forgets the value of the player: the default of a next version of the game
     * is then followed. An option to confirm waits for {@link #confirm}, as in {@link #set}. Main thread.
     */
    public void reset(Option<?> option) {
        checkMainThread();
        resetStates(Set.of(state(option)));
    }

    /**
     * {@link #reset} on several options: all their values change before the first effect is called, in the order of the
     * registrations. Main thread.
     * @throws IllegalArgumentException if no plugin registered one of them
     */
    public void reset(Collection<? extends Option<?>> options) {
        checkMainThread();
        Set<State<?>> toReset = new HashSet<>();
        for (Option<?> option : options)
            toReset.add(state(option));
        resetStates(toReset);
    }

    /**
     * {@link #reset} on the options of a page: all their values change before the first effect is called. Main thread.
     * @throws IllegalArgumentException if no option is in this page
     */
    public void resetPage(String page) {
        reset(page(page));
    }

    /** {@link #reset} on every option: all the values change before the first effect is called. Main thread. */
    public void resetAll() {
        checkMainThread();
        resetStates(new HashSet<>(states.values()));
    }

    // The effects in the order of the registrations, whatever the one of the page
    private void resetStates(Set<State<?>> toReset) {
        List<State<?>> changed = new ArrayList<>();
        for (State<?> state : states.values()) {
            if (toReset.contains(state) && setToDefault(state))
                changed.add(state);
        }
        applyEffects(changed);
    }

    private <T> boolean setToDefault(State<T> state) {
        return change(state, state.option.defaultValue());
    }

    // The value only: true if it changed, for its effect to be called
    private <T> boolean change(State<T> state, T value) {
        state.checkNotApplying();
        boolean changed = !value.equals(state.value);
        if (state.option.needsConfirmation() && effectsCalled && (changed || state.confirmed != null)) {
            if (changed)
                waitForConfirmation(state, value);
        } else if (changed || value.equals(state.option.defaultValue())) {
            // Another value than the default is written, also over one that was refused
            Keep(state, value);
        }
        if (!changed)
            return false;

        state.value = value;
        state.unchecked = false;
        version.incrementAndGet();
        return true;
    }

    // Before the first call of the effects, only the value changes: that call reads it
    private void applyEffects(List<State<?>> changed) {
        for (State<?> state : changed) {
            if (state.started)
                applyEffect(state);
        }
    }

    // The default is not written
    private static <T> void Keep(State<T> state, T value) {
        state.file.set(state.key(), value.equals(state.option.defaultValue()) ? null
                : state.option.type().write(value));
    }

    // Before the value changes. Back to the confirmed value, the option waits no more
    private <T> void waitForConfirmation(State<T> state, T value) {
        if (state.confirmed == null) {
            state.confirmed = state.value;
        } else if (value.equals(state.confirmed)) {
            state.confirmed = null;
            // The default asked for again: a value that was refused is forgotten, as without confirmation
            if (value.equals(state.option.defaultValue()))
                Keep(state, value);
        }
        delayRestarted = true;
        confirmationTimeLeft = isAnyUnconfirmed() ? confirmationSeconds : 0;
    }

    private boolean isAnyUnconfirmed() {
        for (State<?> state : states.values()) {
            if (state.confirmed != null)
                return true;
        }
        return false;
    }

    // A failure is reported and the engine goes on, unless it is strict
    private void applyEffect(State<?> state) {
        try {
            state.apply(engine);
        } catch (RuntimeException e) {
            if (strict)
                throw e;
            Logger.LogException("The effect of the option " + state.option + " failed", e);
        }
    }

    /** The option has its default value. Any thread. */
    public boolean isDefault(Option<?> option) {
        State<?> state = state(option);
        return state.value.equals(state.option.defaultValue());
    }

    /** A number that changes with any value: what shows the options reads them again when it moves. Any thread. */
    public int version() { return version.get(); }

    // ---- Changes to confirm ----

    /**
     * The options changed and not confirmed yet, in the order of the registrations; empty when nothing waits. Main
     * thread.
     */
    public List<Option<?>> unconfirmed() {
        checkMainThread();
        List<Option<?>> result = new ArrayList<>();
        for (State<?> state : states.values()) {
            if (state.confirmed != null)
                result.add(state.option);
        }
        return result;
    }

    /** Keeps the changes that wait for a confirmation for the next runs; nothing without any. Main thread. */
    public void confirm() {
        checkMainThread();
        for (State<?> state : states.values())
            confirm(state);
        confirmationTimeLeft = 0;
    }

    private static <T> void confirm(State<T> state) {
        if (state.confirmed == null)
            return;
        state.confirmed = null;
        Keep(state, state.value);
    }

    /**
     * Undoes the changes that wait for a confirmation: every option gets its confirmed value back, then the effects of
     * these options are called; nothing without any. The engine does it at the end of the delay. Main thread.
     * @throws IllegalStateException from the effect of one of these options
     */
    public void revert() {
        checkMainThread();
        List<State<?>> waiting = new ArrayList<>();
        for (State<?> state : states.values()) {
            if (state.confirmed != null) {
                state.checkNotApplying();
                waiting.add(state);
            }
        }
        if (waiting.isEmpty())
            return;

        // All the values first: an effect that reads several options never sees a mix of the two sets
        for (State<?> state : waiting)
            GiveBack(state);
        confirmationTimeLeft = 0;
        version.incrementAndGet();
        applyEffects(waiting);
    }

    private static <T> void GiveBack(State<T> state) {
        state.value = state.confirmed;
        state.confirmed = null;
    }

    /**
     * The real seconds left before the engine undoes the changes that wait for a confirmation, whatever the pause and
     * the speed of the game; 0 when nothing waits. Any thread.
     */
    public float confirmationTimeLeft() { return confirmationTimeLeft; }

    /**
     * The real seconds given to confirm a change ({@link #DEFAULT_CONFIRMATION_SECONDS} otherwise), from the next change
     * on. Main thread.
     * @throws IllegalArgumentException if they are not above 0
     */
    public void setConfirmationSeconds(float seconds) {
        checkMainThread();
        if (!(seconds > 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("The time to confirm an option must be above 0 second: " + seconds);
        confirmationSeconds = seconds;
    }

    private void tick(float realSeconds) {
        if (confirmationTimeLeft == 0)
            return;
        if (delayRestarted) {
            delayRestarted = false;
            return;
        }
        float left = confirmationTimeLeft - realSeconds;
        if (left > 0) {
            confirmationTimeLeft = left;
            return;
        }
        Logger.Info(Logger.CATEGORY_CONFIG, "Options not confirmed in time, back to their previous value: "
                + unconfirmed());
        revert();
    }

    // ---- Options ----

    /**
     * Every option, in the order of the registrations, which is also the one of their effects: the plugins may show them
     * in another one ({@link #pages}, {@link #page}).
     */
    public List<Option<?>> list() { return options; }

    /**
     * The pages, in the order a screen shows them: those the plugins put first ({@link OptionsSection#pages}), then the
     * others, in the order of their first registered option. One whose options are all hidden is among them.
     */
    public List<String> pages() { return pages; }

    /**
     * The options of a page, in the order a screen shows them: that of the registrations, unless a plugin moved some
     * ({@link OptionsSection#moveAfter}), those of a heading together ({@link Option#heading(String)}). Those that are
     * hidden are among them.
     * @throws IllegalArgumentException if no option is in this page
     */
    public List<Option<?>> page(String page) {
        List<Option<?>> result = new ArrayList<>();
        for (Option<?> option : shown) {
            if (option.page().equals(page))
                result.add(option);
        }
        if (result.isEmpty())
            throw new IllegalArgumentException("No option in the page " + page + ", one of " + pages());
        return result;
    }

    /**
     * The option as this engine registered it, with the default, the bounds and the texts the plugins gave it.
     * @throws IllegalArgumentException if no plugin registered it
     */
    public <T> Option<T> registered(Option<T> option) {
        return state(option).option;
    }

    /** The options matching a name ("game:volume", or "volume" alone), sorted. One = found, several = ambiguous. */
    public List<Option<?>> match(String name) {
        List<Option<?>> result = new ArrayList<>();
        for (Identifier identifier : IdentifierNames.Match(states.keySet(), name))
            result.add(states.get(identifier).option);
        return result;
    }

    /** The names to type: the path alone, the full identifier when another namespace has the same path; sorted. */
    public List<String> completions() {
        return IdentifierNames.Completions(states.keySet());
    }

    private <T> State<T> state(Option<T> option) {
        State<?> state = states.get(option.identifier());
        if (state == null)
            throw new IllegalArgumentException("No option " + option
                    + ": a plugin registers it in IPlugin.register (registry.options())");
        if (state.option.type().valueClass() != option.type().valueClass())
            throw new IllegalArgumentException("The values of the option " + option + " are "
                    + state.option.type().valueClass().getSimpleName() + ", not "
                    + option.type().valueClass().getSimpleName());

        @SuppressWarnings("unchecked") // Same class of values
        State<T> same = (State<T>) state;
        return same;
    }

    void checkMainThread() {
        if (!engine.mainThread().isCurrent())
            throw new IllegalStateException("The options change on the main thread of their engine");
    }

    // The engine, by OptionsAccess
    private static final class Access implements OptionsAccess.IOptionsAccess {
        @Override
        public EngineOptions create(Engine engine, List<OptionDeclaration<?>> declarations, List<Identifier> order,
                                    List<String> firstPages, PlayerData playerData, boolean strict,
                                    List<Option<?>> forgotten) {
            return new EngineOptions(engine, declarations, order, firstPages, playerData, strict, forgotten);
        }

        @Override
        public void applyEffects(EngineOptions options) {
            // All of them first: an effect may read another option
            for (State<?> state : options.states.values())
                options.checkChoice(state);
            for (State<?> state : options.states.values())
                options.applyEffect(state);
            options.effectsCalled = true;
        }

        @Override
        public void tick(EngineOptions options, float realSeconds) { options.tick(realSeconds); }
    }
}
