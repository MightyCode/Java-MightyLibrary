package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.resources.screeneffect.ScreenEffectPresetData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/*
 * The presets applied to a chain, without GL: one per name, the last applied at the end, each with the resource it
 * comes from if any. A resource read again (hot reload) replaces its preset here, and tells the chain when it is the
 * last applied. Nothing is allocated at a tick.
 */
final class ScreenEffectPresets {
    private static final int MAX_PRESETS = 32;

    private static final class Source {
        private final ScreenEffectPresetData data;
        private int version;

        Source(ScreenEffectPresetData data) {
            this.data = data;
            version = data.getVersion();
        }
    }

    private final List<ScreenEffectPreset> presets = new ArrayList<>();
    private final List<ScreenEffectPreset> readOnly = Collections.unmodifiableList(presets);
    // At the index of its preset, null for a preset of the code
    private final List<Source> sources = new ArrayList<>();

    // data: null for a preset of the code; one of this list applied again (the command effects) keeps its resource
    void applied(ScreenEffectPreset applied, ScreenEffectPresetData data) {
        Source source = data == null ? null : new Source(data);
        for (int i = presets.size() - 1; i >= 0; --i) {
            if (source == null && presets.get(i) == applied)
                source = sources.get(i);
            if (presets.get(i).name().equals(applied.name()))
                remove(i);
        }
        // A game that makes a preset of another name each time keeps the last ones
        if (presets.size() == MAX_PRESETS)
            remove(0);
        presets.add(applied);
        sources.add(source);
    }

    private void remove(int index) {
        presets.remove(index);
        sources.remove(index);
    }

    /*
     * Takes the presets whose resource was read again, and returns the last applied when its values changed: to apply
     * again. Null otherwise, and when the same values came back (a batch released then loaded again).
     */
    ScreenEffectPreset reloaded() {
        ScreenEffectPreset changed = null;
        for (int i = 0; i < presets.size(); ++i) {
            Source source = sources.get(i);
            if (source == null || source.version == source.data.getVersion())
                continue;
            ScreenEffectPreset fresh = source.data.preset();
            // Unloaded meanwhile: the preset applied stays
            if (fresh == null)
                continue;

            source.version = source.data.getVersion();
            boolean same = fresh.sameValues(presets.get(i));
            presets.set(i, fresh);
            if (!same && i == presets.size() - 1)
                changed = fresh;
        }
        return changed;
    }

    // The last applied, null when none was
    ScreenEffectPreset last() {
        return presets.isEmpty() ? null : presets.get(presets.size() - 1);
    }

    List<ScreenEffectPreset> all() {
        return readOnly;
    }
}
