package io.github.mightycode.mightylib.options;

import java.util.List;
import java.util.Locale;

/** On or off ({@link Option#toggle}). */
public final class ToggleType implements OptionType<Boolean> {
    static final ToggleType INSTANCE = new ToggleType();

    private static final String ON = "on";
    private static final String OFF = "off";

    private ToggleType() {}

    @Override
    public Class<Boolean> valueClass() { return Boolean.class; }

    @Override
    public Object write(Boolean value) { return value; }

    @Override
    public Boolean read(Object json) {
        if (json instanceof Boolean)
            return (Boolean) json;
        throw new IllegalArgumentException("true or false expected, not " + json);
    }

    @Override
    public Boolean constrain(Boolean value, IOptionValues values) { return value; }

    /** "on" or "off", "true" or "false" too. */
    @Override
    public Boolean parse(String text) {
        switch (text.toLowerCase(Locale.ROOT)) {
            case ON:
            case "true":
                return true;
            case OFF:
            case "false":
                return false;
            default:
                throw new IllegalArgumentException("on or off expected, not " + text);
        }
    }

    @Override
    public String format(Boolean value) { return value ? ON : OFF; }

    @Override
    public List<String> completions(IOptionValues values) { return List.of(ON, OFF); }

    @Override
    public String allowed(IOptionValues values) { return "on or off"; }
}
