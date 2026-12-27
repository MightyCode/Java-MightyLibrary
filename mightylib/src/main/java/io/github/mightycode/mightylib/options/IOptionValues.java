package io.github.mightycode.mightylib.options;

/**
 * Where the values of the options are read: those of the engine ({@link EngineOptions}), or those a player is choosing.
 * Given to what depends on other options: the choices of a list ({@link Option#choice}), the condition of an option
 * ({@link Option#enabledWhen}) and the types.
 */
public interface IOptionValues {
    /** Every option at the default of its constant, whatever the engine: a declaration is checked against it. */
    IOptionValues DEFAULTS = new IOptionValues() {
        @Override
        public <T> T get(Option<T> option) { return option.defaultValue(); }
    };

    /** The value of the option here, never null. */
    <T> T get(Option<T> option);
}
