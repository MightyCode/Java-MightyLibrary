package io.github.mightycode.mightylib.options;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.options.internal.OptionsAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.IdentifierNames;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The values of the options of an engine (Engine.options): the ones the player changed, read from the folder of the
 * player before the window is open, and the defaults of the others. A change is kept at once: options/player and
 * options/machine hold a file by namespace, with the values that differ from their default only. The values are read
 * from any thread, changed on the main thread.
 */
public final class EngineOptions {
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
    private final AtomicInteger version = new AtomicInteger();

    private EngineOptions(Engine engine, List<OptionDeclaration<?>> declarations, PlayerData playerData,
                          boolean strict) {
        this.engine = engine;
        this.strict = strict;
        Map<String, OptionFile> files = new HashMap<>();
        List<Option<?>> list = new ArrayList<>(declarations.size());
        for (OptionDeclaration<?> declaration : declarations) {
            Option<?> option = declaration.option();
            OptionFile file = files.computeIfAbsent(option.scope().folder + option.identifier().namespace(),
                    key -> new OptionFile(playerData, option.scope(), option.identifier().namespace()));
            State<?> state = new State<>(declaration, file);
            Read(state);
            states.put(option.identifier(), state);
            list.add(option);
        }
        options = List.copyOf(list);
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
                Allow(state, read);
            }
        } catch (RuntimeException e) {
            Refuse(state, e);
        }
    }

    private static <T> void Allow(State<T> state, T read) {
        T defaultValue = state.option.defaultValue();
        T allowed = read.equals(defaultValue) ? read : state.option.type().constrain(read);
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
            Allow(state, read);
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
    public <T> T get(Option<T> option) {
        return state(option).value;
    }

    /**
     * Changes the option and keeps the value for the next runs: the nearest value allowed (bounds, step). Its effect is
     * called if the value changes. Main thread.
     * @throws IllegalArgumentException if no plugin registered the option, or the value is not one of its choices
     * @throws IllegalStateException    from the effect of this option
     */
    public <T> void set(Option<T> option, T value) {
        checkMainThread();
        State<T> state = state(option);
        Objects.requireNonNull(value, "value");
        T allowed = value.equals(state.option.defaultValue()) ? value : state.option.type().constrain(value);
        if (allowed == null)
            throw new IllegalArgumentException("The option " + option + " does not allow " + value + ": "
                    + state.option.type().allowed());
        change(state, allowed);
    }

    /**
     * Gives the option its default back and forgets the value of the player: the default of a next version of the game
     * is then followed. Main thread.
     */
    public void reset(Option<?> option) {
        checkMainThread();
        resetState(state(option));
    }

    /**
     * {@link #reset} on the options of a page. Main thread.
     * @throws IllegalArgumentException if no option is in this page
     */
    public void resetPage(String page) {
        checkMainThread();
        for (Option<?> option : page(page))
            resetState(state(option));
    }

    /** {@link #reset} on every option. Main thread. */
    public void resetAll() {
        checkMainThread();
        for (State<?> state : states.values())
            resetState(state);
    }

    private <T> void resetState(State<T> state) {
        change(state, state.option.defaultValue());
    }

    private <T> void change(State<T> state, T value) {
        state.checkNotApplying();
        boolean changed = !value.equals(state.value);
        boolean isDefault = value.equals(state.option.defaultValue());
        // The default is not written; another value is, also over one that was refused
        if (isDefault || changed)
            state.file.set(state.key(), isDefault ? null : state.option.type().write(value));
        if (!changed)
            return;

        state.value = value;
        state.unchecked = false;
        version.incrementAndGet();
        // Before the first call of the effects, only the value changes: that call reads it
        if (state.started)
            applyEffect(state);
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

    // ---- Options ----

    /** Every option, in the order of the registrations. */
    public List<Option<?>> list() { return options; }

    /** The pages, in the order of their first option. */
    public List<String> pages() {
        LinkedHashSet<String> pages = new LinkedHashSet<>();
        for (Option<?> option : options)
            pages.add(option.page());
        return List.copyOf(pages);
    }

    /**
     * The options of a page, in the order of the registrations.
     * @throws IllegalArgumentException if no option is in this page
     */
    public List<Option<?>> page(String page) {
        List<Option<?>> result = new ArrayList<>();
        for (Option<?> option : options) {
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

    private void checkMainThread() {
        if (!engine.mainThread().isCurrent())
            throw new IllegalStateException("The options change on the main thread of their engine");
    }

    // The engine, by OptionsAccess
    private static final class Access implements OptionsAccess.IOptionsAccess {
        @Override
        public EngineOptions create(Engine engine, List<OptionDeclaration<?>> declarations, PlayerData playerData,
                                    boolean strict) {
            return new EngineOptions(engine, declarations, playerData, strict);
        }

        @Override
        public void applyEffects(EngineOptions options) {
            // All of them first: an effect may read another option
            for (State<?> state : options.states.values())
                options.checkChoice(state);
            for (State<?> state : options.states.values())
                options.applyEffect(state);
        }
    }
}
