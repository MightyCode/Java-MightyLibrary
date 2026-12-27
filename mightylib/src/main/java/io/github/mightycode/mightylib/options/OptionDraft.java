package io.github.mightycode.mightylib.options;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Values a player is choosing, applied together ({@link EngineOptions#draft}): nothing changes in the engine before
 * {@link #apply}, so that going through the resolutions does not change the one of the screen at each step. Read as the
 * options of the engine: the value chosen here, the one of the engine for the other options. Main thread.
 */
public final class OptionDraft implements IOptionValues {
    private final EngineOptions options;
    // The values that differ from those of the engine, by option as the engine registered it
    private final Map<Option<?>, Object> values = new LinkedHashMap<>();
    private int version;
    // The version of the options these values were compared with
    private int followed;

    OptionDraft(EngineOptions options) {
        this.options = options;
        followed = options.version();
    }

    /**
     * The value chosen here, else the one of the engine.
     * @throws IllegalArgumentException if no plugin registered the option
     */
    @Override
    public <T> T get(Option<T> option) {
        options.checkMainThread();
        // Checks the option, the class of its values included
        T current = options.get(option);
        follow();
        @SuppressWarnings("unchecked") // Written by put, for the same option
        T chosen = (T) values.get(option);
        return chosen == null ? current : chosen;
    }

    /**
     * Chooses the nearest value allowed (bounds, step), without any effect; the one of the engine leaves nothing to
     * apply for this option. The other values chosen here that this one makes impossible (a refresh rate the resolution
     * has not) go back to the nearest one allowed, else to their default.
     * @throws IllegalArgumentException if no plugin registered the option, or the value is not one of its choices
     */
    public <T> void set(Option<T> option, T value) {
        options.checkMainThread();
        follow();
        Option<T> registered = options.registered(option);
        put(registered, EngineOptions.Allowed(registered, value, this));
        settle();
    }

    /** Chooses the default of the option, as {@link #set}. */
    public void reset(Option<?> option) {
        options.checkMainThread();
        follow();
        putDefault(options.registered(option));
        settle();
    }

    /**
     * Chooses as the player of a screen of options does. The value waits here for an option to confirm
     * ({@link Option#needsConfirmation}), and when only the other values chosen here allow it; else the engine has it at
     * once ({@link EngineOptions#set}) and nothing waits any more for this option. Nothing changes when its choices do
     * not have it any more (a screen unplugged since they were shown).
     * @return whether the option now has this very value here; false when it is another one, the nearest allowed or the
     *         one it had: the widget that chose it is to be shown again, though the versions may not have moved
     * @throws IllegalArgumentException if no plugin registered the option
     * @throws IllegalStateException    from the effect of this option, which has the value all the same
     */
    public <T> boolean choose(Option<T> option, T value) {
        options.checkMainThread();
        follow();
        Option<T> registered = options.registered(option);
        T allowed = Nearest(registered, value, this);
        if (allowed == null)
            return false;

        // The engine may allow none, or only a farther one
        if (registered.needsConfirmation() || !allowed.equals(Nearest(registered, value, options))) {
            set(registered, value);
        } else {
            options.checkNotApplying(List.of(registered));
            try {
                options.set(registered, value);
            } finally {
                // It may have waited before
                discard(registered);
            }
        }
        return value.equals(get(registered));
    }

    // As EngineOptions.Allowed (the default always is), null for none
    private static <T> T Nearest(Option<T> option, T value, IOptionValues values) {
        return value.equals(option.defaultValue()) ? value : option.type().constrain(value, values);
    }

    /**
     * Chooses the default of these options as the player of a screen of options does: at once in the engine
     * ({@link EngineOptions#reset(Collection)}), but those to confirm, which wait here.
     * @throws IllegalArgumentException if no plugin registered one of them
     * @throws IllegalStateException    from the effect of one of these options
     */
    public void chooseDefaults(Collection<? extends Option<?>> toReset) {
        options.checkMainThread();
        List<Option<?>> registered = new ArrayList<>(toReset.size());
        for (Option<?> option : toReset)
            registered.add(options.registered(option));
        List<Option<?>> atOnce = new ArrayList<>(registered);
        // One already at its default has nothing to confirm: its value that was refused in the file is forgotten
        atOnce.removeIf(option -> option.needsConfirmation() && !options.isDefault(option));
        options.checkNotApplying(atOnce);
        try {
            options.reset(atOnce);
        } finally {
            for (Option<?> option : registered)
                reset(option);
        }
    }

    /** The options whose value here is not the one of the engine, in the order of the registrations. */
    public List<Option<?>> options() {
        options.checkMainThread();
        follow();
        List<Option<?>> result = new ArrayList<>(values.size());
        for (Option<?> option : options.list()) {
            if (values.containsKey(option))
                result.add(option);
        }
        return result;
    }

    /** Nothing to apply. */
    public boolean isEmpty() {
        options.checkMainThread();
        follow();
        return values.isEmpty();
    }

    /**
     * A number that changes with the values chosen here, not with those of the engine
     * ({@link EngineOptions#version}): what shows them compares both.
     */
    public int version() {
        options.checkMainThread();
        follow();
        return version;
    }

    /**
     * Forgets the value chosen here for this option: the one of the engine again. The other values it makes impossible
     * change too, as with {@link #set}.
     * @throws IllegalArgumentException if no plugin registered the option
     */
    public void discard(Option<?> option) {
        options.checkMainThread();
        follow();
        if (values.remove(options.registered(option)) == null)
            return;
        ++version;
        settle();
    }

    /** Forgets the values chosen here: those of the engine again. */
    public void discard() {
        options.checkMainThread();
        if (values.isEmpty())
            return;
        values.clear();
        ++version;
    }

    /**
     * Gives the values to the engine as {@link EngineOptions#set} does, but all of them before the first effect is
     * called: an effect that reads several options never sees a mix. Those to confirm then wait for it
     * ({@link EngineOptions#unconfirmed}). The draft is empty after, and can be used again.
     * @throws IllegalStateException from the effect of one of these options
     */
    public void apply() {
        options.checkMainThread();
        follow();
        // A list of the machine may have changed without any option: a screen unplugged
        settle();
        if (values.isEmpty())
            return;

        Map<Option<?>, Object> chosen = new LinkedHashMap<>();
        for (Option<?> option : options())
            chosen.put(option, values.get(option));
        options.checkNotApplying(chosen.keySet());
        // Before the effects, which may read it, or fail
        discard();
        options.setAll(chosen);
    }

    // The engine changed since the last look (a command, an undoing): a value it has now is no longer to apply, and
    // another option may have made one impossible
    private void follow() {
        if (followed == options.version())
            return;
        // First: what follows reads these values
        followed = options.version();
        if (values.entrySet().removeIf(entry -> entry.getValue().equals(options.get(entry.getKey()))))
            ++version;
        settle();
    }

    // The values the others no longer allow. Each change may bring another one: from the screen to its resolution, then
    // to its refresh rate
    private void settle() {
        boolean changed = !values.isEmpty();
        for (int round = options.list().size(); changed && round > 0; --round) {
            changed = false;
            for (Option<?> option : List.copyOf(values.keySet()))
                changed |= settle(option);
        }
    }

    private <T> boolean settle(Option<T> option) {
        T value = get(option);
        // The default is always allowed
        if (value.equals(option.defaultValue()))
            return false;
        T allowed = option.type().constrain(value, this);
        return put(option, allowed == null ? option.defaultValue() : allowed);
    }

    private <T> void putDefault(Option<T> option) {
        put(option, option.defaultValue());
    }

    // True if the value here changed
    private <T> boolean put(Option<T> option, T value) {
        if (value.equals(get(option)))
            return false;
        if (value.equals(options.get(option)))
            values.remove(option);
        else
            values.put(option, value);
        ++version;
        return true;
    }
}
