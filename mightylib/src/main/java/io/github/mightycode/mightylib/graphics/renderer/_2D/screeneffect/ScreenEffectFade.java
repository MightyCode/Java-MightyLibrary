package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.Tweening;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.Durations;

import java.util.ArrayList;
import java.util.List;

/*
 * The parameters of a chain fading to the values of the presets applied, without GL: one fade per parameter, from
 * the value it had when the preset was applied to the value of the preset, each with its own duration. A preset
 * applied while others fade takes over the parameters it names (from where they are) and leaves the others to
 * their fade. Nothing is allocated at a tick.
 */
final class ScreenEffectFade {
    private static final class Slot {
        private ScreenEffect2D effect;
        private ScreenEffectParameter parameter;
        private final float[] start = new float[4];
        private final float[] end = new float[4];
        private double elapsed;
        private float duration;
        private ETweeningType curve;
        private ETweeningBehaviour behaviour;
    }

    // The fades in progress first (active), the slots kept for the next ones after them
    private final List<Slot> slots = new ArrayList<>();
    private int active;
    private ETweeningType curve = ETweeningType.Linear;
    private ETweeningBehaviour behaviour = ETweeningBehaviour.InOut;
    private final float[] scratch = new float[4];

    // The curve of the fades started from now on
    void setCurve(ETweeningType curve, ETweeningBehaviour behaviour) {
        this.curve = curve;
        this.behaviour = behaviour;
    }

    /*
     * Applies the preset to the effects of the list: at once when seconds is 0 or less, else by a fade of that
     * duration. A value whose effect or parameter is unknown, or of another kind, is reported and left out.
     */
    void start(ScreenEffectList list, ScreenEffectPreset preset, float seconds) {
        for (int i = 0; i < preset.size(); ++i) {
            ScreenEffect2D effect = list.get(preset.effect(i));
            ScreenEffectParameter parameter = effect == null ? null : effect.parameter(preset.parameter(i));
            String refusal = effect == null ? "the chain has no effect " + preset.effect(i)
                    : parameter == null ? "the effect " + effect.name() + " has no parameter " + preset.parameter(i)
                    : Mismatch(parameter, preset, i);
            if (refusal != null) {
                Logger.Warn(Logger.CATEGORY_GL, "Preset " + preset.name() + " of screen effects: " + refusal
                        + ", value left out");
                continue;
            }

            stop(parameter);
            boolean table = parameter.kind() == EScreenEffectParameter.LUT;
            if (!(seconds > 0f)) {
                if (table)
                    parameter.setTexture(preset.texture(i));
                else
                    parameter.fade(Values(preset, i, scratch), scratch, 1f);
                continue;
            }

            Slot slot = take();
            slot.effect = effect;
            slot.parameter = parameter;
            slot.elapsed = 0f;
            slot.duration = seconds;
            slot.curve = curve;
            slot.behaviour = behaviour;
            if (table) {
                parameter.fadeTo(preset.texture(i));
            } else {
                parameter.copyTo(slot.start);
                Values(preset, i, slot.end);
            }
        }
    }

    private static float[] Values(ScreenEffectPreset preset, int index, float[] out) {
        for (int i = 0; i < 4; ++i)
            out[i] = i < preset.components(index) ? preset.value(index, i) : 0f;
        return out;
    }

    // Why the value of the preset can't be given to the parameter, null when it can
    private static String Mismatch(ScreenEffectParameter parameter, ScreenEffectPreset preset, int index) {
        if (parameter.components() == preset.components(index))
            return null;
        return "the parameter " + parameter.name() + " of " + preset.effect(index) + " is a "
                + parameter.kind() + (parameter.components() > 1 ? " of " + parameter.components() + " numbers" : "")
                + ", not " + (preset.components(index) == 0 ? "a texture" : preset.components(index) + " number(s)");
    }

    private Slot take() {
        if (active == slots.size())
            slots.add(new Slot());
        return slots.get(active++);
    }

    // The fade of this parameter, if any, ends where it is
    private void stop(ScreenEffectParameter parameter) {
        for (int i = 0; i < active; ++i) {
            if (slots.get(i).parameter == parameter) {
                release(i);
                return;
            }
        }
    }

    // The effect leaves the chain: its fades end where they are
    void forget(ScreenEffect2D effect) {
        for (int i = active - 1; i >= 0; --i) {
            if (slots.get(i).effect == effect)
                release(i);
        }
    }

    void clear() {
        while (active > 0)
            release(active - 1);
    }

    // The slot goes after the active ones, kept for a next fade
    private void release(int index) {
        Slot slot = slots.get(index);
        slot.effect = null;
        slot.parameter = null;
        --active;
        slots.set(index, slots.get(active));
        slots.set(active, slot);
    }

    // A tick of the clock of the chain
    void update(float seconds) {
        for (int i = active - 1; i >= 0; --i) {
            Slot slot = slots.get(i);
            slot.elapsed += seconds;
            boolean over = Durations.IsOver(slot.duration - slot.elapsed);
            float amount = over ? 1f : Tweening.Evaluate(slot.curve, slot.behaviour, (float) slot.elapsed, 0f,
                    1f, slot.duration);
            if (slot.parameter.kind() == EScreenEffectParameter.LUT)
                slot.parameter.fadeMix(amount, over);
            else
                slot.parameter.fade(slot.start, slot.end, amount);
            if (over)
                release(i);
        }
    }

    // Parameters fading now
    int active() {
        return active;
    }
}
