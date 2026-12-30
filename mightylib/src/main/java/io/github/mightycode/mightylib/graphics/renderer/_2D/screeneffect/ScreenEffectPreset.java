package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.utils.math.color.Color4f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * A named set of values for the parameters of the effects of a chain (an ambiance): each value is given to a
 * parameter of an effect, both found by their name when the preset is applied
 * ({@link ScreenEffects2D#transitionTo}). A parameter the preset does not name keeps its value. The values are
 * copied when the preset is applied: changing it afterwards changes nothing until it is applied again. A file
 * .screeneffects gives one too ({@link io.github.mightycode.mightylib.resources.screeneffect.ScreenEffectPresetData}).
 */
public final class ScreenEffectPreset {
    private final String name;
    private final List<Entry> entries = new ArrayList<>();

    public ScreenEffectPreset(String name) {
        this.name = Objects.requireNonNull(name, "name");
    }

    public String name() {
        return name;
    }

    /** The value of a number (clamped to the bounds of the parameter when applied). */
    public ScreenEffectPreset set(String effect, String parameter, float number) {
        return put(effect, parameter, null, number);
    }

    /** The value of a vector of two numbers. */
    public ScreenEffectPreset set(String effect, String parameter, float x, float y) {
        return put(effect, parameter, null, x, y);
    }

    /** The value of a vector of three numbers. */
    public ScreenEffectPreset set(String effect, String parameter, float x, float y, float z) {
        return put(effect, parameter, null, x, y, z);
    }

    /** The value of a vector of four numbers. */
    public ScreenEffectPreset set(String effect, String parameter, float x, float y, float z, float w) {
        return put(effect, parameter, null, x, y, z, w);
    }

    /** The value of a color (sRGB, copied). */
    public ScreenEffectPreset setColor(String effect, String parameter, Color4f color) {
        return put(effect, parameter, null, color.getR(), color.getG(), color.getB(), color.getA());
    }

    /** The texture of a color lookup table. */
    public ScreenEffectPreset setTexture(String effect, String parameter, String texture) {
        return put(effect, parameter, Objects.requireNonNull(texture, "texture"));
    }

    private ScreenEffectPreset put(String effect, String parameter, String texture, float... values) {
        Objects.requireNonNull(effect, "effect");
        Objects.requireNonNull(parameter, "parameter");
        int index = indexOf(effect, parameter);
        Entry entry = new Entry(effect, parameter, texture, values);
        if (index == -1)
            entries.add(entry);
        else
            entries.set(index, entry);
        return this;
    }

    /** Takes the value of this parameter out of the preset; false when it had none. */
    public boolean remove(String effect, String parameter) {
        int index = indexOf(effect, parameter);
        if (index == -1)
            return false;
        entries.remove(index);
        return true;
    }

    /** True when the preset gives a value to this parameter. */
    public boolean has(String effect, String parameter) {
        return indexOf(effect, parameter) != -1;
    }

    private int indexOf(String effect, String parameter) {
        for (int i = 0; i < entries.size(); ++i) {
            Entry entry = entries.get(i);
            if (entry.effect.equals(effect) && entry.parameter.equals(parameter))
                return i;
        }
        return -1;
    }

    /** Values in the preset, read by their index from 0 in the order they were first given. */
    public int size() {
        return entries.size();
    }

    /** The name of the effect of the value at this index. */
    public String effect(int index) {
        return entries.get(index).effect;
    }

    /** The name of the parameter of the value at this index. */
    public String parameter(int index) {
        return entries.get(index).parameter;
    }

    /** Numbers of the value at this index: 1 to 4, 0 for the texture of a table. */
    public int components(int index) {
        return entries.get(index).values.length;
    }

    /** A number of the value at this index (component: 0 to components(index) - 1). */
    public float value(int index, int component) {
        return entries.get(index).values[component];
    }

    /** The texture of the value at this index, null when it is not a table. */
    public String texture(int index) {
        return entries.get(index).texture;
    }

    // True when both give the same values to the same parameters, whatever their names and their order
    boolean sameValues(ScreenEffectPreset other) {
        if (entries.size() != other.entries.size())
            return false;
        for (Entry entry : entries) {
            int index = other.indexOf(entry.effect, entry.parameter);
            if (index == -1)
                return false;
            Entry its = other.entries.get(index);
            if (!Objects.equals(entry.texture, its.texture) || !Arrays.equals(entry.values, its.values))
                return false;
        }
        return true;
    }

    private static final class Entry {
        private final String effect;
        private final String parameter;
        private final String texture;
        private final float[] values;

        Entry(String effect, String parameter, String texture, float[] values) {
            this.effect = effect;
            this.parameter = parameter;
            this.texture = texture;
            this.values = values;
        }
    }
}
