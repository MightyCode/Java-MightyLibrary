package io.github.mightycode.mightylib.sounds.internal;

import io.github.mightycode.mightylib.sounds.ESoundPriority;

import java.util.Locale;

/** The priorities as the data of a game writes them: its scripts, its maps, its descriptions of sounds. */
public final class SoundPriorities {
    /** The names of the priorities, for the messages. */
    public static final String NAMES = "low, normal, high or always";

    private SoundPriorities() {}

    /** The priority of this name (low, normal, high, always), {@code null} for another text or none. */
    public static ESoundPriority Of(String name) {
        for (ESoundPriority priority : ESoundPriority.values()) {
            if (priority.name().toLowerCase(Locale.ROOT).equals(name))
                return priority;
        }
        return null;
    }
}
