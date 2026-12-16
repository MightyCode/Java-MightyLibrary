package io.github.mightycode.mightylib.tweaks;

import java.util.Objects;

// The storage of one value of a tweak, whatever its type: i (bool 0/1, int, ordinal of an enum), x y z w (float in x,
// vector in x y, color in x y z w), text (string); the fields a type does not use stay 0 or null, so that two values
// of a type compare by all their fields. Mutable: the slot of an engine (or of an instance tweak) is changed in place
// by the setters, on the thread of its engine
final class TweakValue {
    int i;
    float x;
    float y;
    float z;
    float w;
    String text;

    TweakValue copy() {
        TweakValue copy = new TweakValue();
        copy.setFrom(this);
        return copy;
    }

    void setFrom(TweakValue other) {
        i = other.i;
        x = other.x;
        y = other.y;
        z = other.z;
        w = other.w;
        text = other.text;
    }

    boolean sameAs(TweakValue other) {
        return i == other.i && Float.floatToIntBits(x) == Float.floatToIntBits(other.x)
                && Float.floatToIntBits(y) == Float.floatToIntBits(other.y)
                && Float.floatToIntBits(z) == Float.floatToIntBits(other.z)
                && Float.floatToIntBits(w) == Float.floatToIntBits(other.w)
                && Objects.equals(text, other.text);
    }

    static TweakValue OfInt(int value) {
        TweakValue tweakValue = new TweakValue();
        tweakValue.i = value;
        return tweakValue;
    }

    static TweakValue OfFloats(float x, float y, float z, float w) {
        TweakValue tweakValue = new TweakValue();
        tweakValue.x = x;
        tweakValue.y = y;
        tweakValue.z = z;
        tweakValue.w = w;
        return tweakValue;
    }

    static TweakValue OfText(String text) {
        TweakValue tweakValue = new TweakValue();
        tweakValue.text = text;
        return tweakValue;
    }
}
