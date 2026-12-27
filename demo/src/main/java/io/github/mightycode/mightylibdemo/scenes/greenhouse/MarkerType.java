package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.options.OptionType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A type of options of the game, with a widget of its own ({@link MarkerWidget}): a color chosen by its look instead of
 * its name.
 */
public final class MarkerType implements OptionType<EMarker> {
    @Override
    public Class<EMarker> valueClass() { return EMarker.class; }

    @Override
    public Object write(EMarker value) { return Name(value); }

    @Override
    public EMarker read(Object json) {
        for (EMarker marker : EMarker.values()) {
            if (Name(marker).equals(json))
                return marker;
        }
        throw new IllegalArgumentException(json + " is not one of " + Names());
    }

    @Override
    public EMarker constrain(EMarker value, IOptionValues values) { return value; }

    @Override
    public List<String> completions(IOptionValues values) { return Names(); }

    @Override
    public String allowed(IOptionValues values) { return String.join(", ", Names()); }

    private static List<String> Names() {
        List<String> names = new ArrayList<>();
        for (EMarker marker : EMarker.values())
            names.add(Name(marker));
        return names;
    }

    private static String Name(EMarker marker) { return marker.name().toLowerCase(Locale.ROOT); }
}
