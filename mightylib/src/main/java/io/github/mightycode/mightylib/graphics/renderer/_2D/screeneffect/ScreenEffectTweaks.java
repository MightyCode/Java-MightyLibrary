package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.tweaks.BoolTweak;
import io.github.mightycode.mightylib.tweaks.ColorTweak;
import io.github.mightycode.mightylib.tweaks.FloatTweak;
import io.github.mightycode.mightylib.tweaks.StringTweak;
import io.github.mightycode.mightylib.tweaks.Tweak;
import io.github.mightycode.mightylib.tweaks.TweakGroup;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.tweaks.Vector2Tweak;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/*
 * The tweakable values of an effect in a chain (group screen_effects.<effect>): on or off, and its parameters. A
 * value tweaked by hand holds the parameter: what the game, a preset or the effect gives it is kept behind, and
 * shown again once the tweak is reset. The default of a tweak follows the value given, once it rests: a value that
 * moves at each tick (a fade, a flash) would rewrite the default, and what lists it, at each tick.
 */
final class ScreenEffectTweaks {
    static final String GROUP = "screen_effects";
    private static final String ENABLED = "enabled";

    private final ScreenEffect2D effect;
    private final TweakGroup group;
    private final BoolTweak enabled;
    private final List<Binding> bindings = new ArrayList<>();

    ScreenEffectTweaks(ScreenEffect2D effect) {
        this.effect = effect;
        group = Tweaks.group(GROUP + "." + NameOf(effect.name()));
        enabled = group.boolValue(ENABLED, effect.isGivenEnabled()).describe("The effect is applied, or skipped");
        // The next defaults do not come from a line of the game: the place of the declaration stays
        group.declaringAt(enabled.site());
        for (ScreenEffectParameter parameter : effect.parameters()) {
            if (parameter.kind() == EScreenEffectParameter.VECTOR && parameter.components() > 2) {
                for (int i = 0; i < parameter.components(); ++i)
                    bind(parameter, NameOf(parameter.name()) + "." + "xyzw".charAt(i), i);
            } else {
                bind(parameter, NameOf(parameter.name()), 0);
            }
        }
    }

    // A name of tweak: lowercase, the other characters as '-'
    static String NameOf(String name) {
        StringBuilder tweak = new StringBuilder();
        for (char character : name.toLowerCase(Locale.ROOT).toCharArray())
            tweak.append((character >= 'a' && character <= 'z') || (character >= '0' && character <= '9')
                    || character == '_' || character == '-' ? character : '-');
        return tweak.toString();
    }

    private void bind(ScreenEffectParameter parameter, String name, int component) {
        // Two names the tweaks can't tell apart: the first one only
        if (name.isEmpty() || group.find(name) != null)
            return;

        Tweak<?> tweak;
        switch (parameter.kind()) {
            case NUMBER:
                FloatTweak number = group.floatValue(name, parameter.given(0));
                if (Float.isFinite(parameter.min()) && Float.isFinite(parameter.max()))
                    number.range(parameter.min(), parameter.max());
                tweak = number;
                break;
            case COLOR:
                tweak = group.colorValue(name, Channel(parameter.given(0)), Channel(parameter.given(1)),
                        Channel(parameter.given(2)), Channel(parameter.given(3)));
                break;
            case LUT:
                tweak = group.stringValue(name, parameter.givenTexture()).describe("Texture of the table");
                break;
            default:
                tweak = parameter.components() == 2
                        ? group.vector2Value(name, parameter.given(0), parameter.given(1))
                        : group.floatValue(name, parameter.given(component));
                break;
        }
        bindings.add(new Binding(parameter, tweak, component));
    }

    private static float Channel(float value) {
        return Float.isNaN(value) ? 0f : Math.max(0f, Math.min(1f, value));
    }

    // At each tick, after the effects moved
    void sync() {
        enabled.setDefault(effect.isGivenEnabled());
        effect.holdEnabled(enabled.isChanged(), enabled.get());
        for (int i = 0; i < bindings.size(); ++i)
            bindings.get(i).sync();
    }

    // The effect leaves the chain: its values are those given again
    void close() {
        group.close();
        effect.holdEnabled(false, true);
        for (Binding binding : bindings)
            binding.parameter.free();
    }

    TweakGroup group() {
        return group;
    }

    private static final class Binding {
        private final ScreenEffectParameter parameter;
        private final Tweak<?> tweak;
        // The component of a vector of three or four numbers, given one tweak each
        private final int component;
        // The value given at the last tick
        private final float[] seen = new float[4];
        private final Vector4f color = new Vector4f();

        Binding(ScreenEffectParameter parameter, Tweak<?> tweak, int component) {
            this.parameter = parameter;
            this.tweak = tweak;
            this.component = component;
        }

        void sync() {
            if (rests())
                giveDefault();

            if (tweak.isChanged())
                hold();
            else
                parameter.free(component, tweak instanceof FloatTweak ? 1 : 4);
        }

        private boolean rests() {
            boolean same = true;
            for (int i = 0; i < 4; ++i) {
                float value = parameter.given(i);
                same &= value == seen[i] && Float.isFinite(value);
                seen[i] = value;
            }
            return same;
        }

        // Nothing is done when the default is the same already
        private void giveDefault() {
            if (tweak instanceof FloatTweak)
                ((FloatTweak) tweak).setDefault(parameter.given(component));
            else if (tweak instanceof ColorTweak)
                ((ColorTweak) tweak).setDefault(Channel(parameter.given(0)), Channel(parameter.given(1)),
                        Channel(parameter.given(2)), Channel(parameter.given(3)));
            else if (tweak instanceof Vector2Tweak)
                ((Vector2Tweak) tweak).setDefault(parameter.given(0), parameter.given(1));
            else
                ((StringTweak) tweak).setDefault(parameter.givenTexture());
        }

        private void hold() {
            if (tweak instanceof FloatTweak) {
                parameter.hold(component, ((FloatTweak) tweak).get());
            } else if (tweak instanceof ColorTweak) {
                ((ColorTweak) tweak).get(color);
                for (int i = 0; i < 4; ++i)
                    parameter.hold(i, color.get(i));
            } else if (tweak instanceof Vector2Tweak) {
                parameter.hold(0, ((Vector2Tweak) tweak).x());
                parameter.hold(1, ((Vector2Tweak) tweak).y());
            } else {
                parameter.holdTexture(((StringTweak) tweak).get());
            }
        }
    }
}
