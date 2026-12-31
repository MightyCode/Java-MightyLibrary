package io.github.mightycode.mightylib.resources.sound;

import io.github.mightycode.mightylib.sounds.ESoundOrder;
import io.github.mightycode.mightylib.sounds.ESoundPriority;
import io.github.mightycode.mightylib.sounds.ISoundFalloff;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * What a sound made of several files plays ({@link SoundData#description}): the sounds one is drawn from at each launch,
 * the volume and the pitch drawn with it, the settings the launch does not give, and how often it is heard. Immutable.
 */
public final class SoundDescription {
    private final List<Variant> variants;
    private final ESoundOrder order;
    private final float minVolume;
    private final float maxVolume;
    private final float minPitch;
    private final float maxPitch;
    private final String node;
    private final ESoundPriority priority;
    private final float range;
    private final float fullVolumeRadius;
    private final ISoundFalloff falloff;
    private final float panWidth;
    private final int maxVoices;
    private final float minInterval;

    private SoundDescription(Builder builder) {
        // Copied: the builder still changes its last one
        List<Variant> copies = new ArrayList<>();
        for (Variant variant : builder.variants)
            copies.add(new Variant(variant));
        variants = Collections.unmodifiableList(copies);
        order = builder.order;
        minVolume = builder.minVolume;
        maxVolume = builder.maxVolume;
        minPitch = builder.minPitch;
        maxPitch = builder.maxPitch;
        node = builder.node;
        priority = builder.priority;
        range = builder.range;
        fullVolumeRadius = builder.fullVolumeRadius;
        falloff = builder.falloff;
        panWidth = builder.panWidth;
        maxVoices = builder.maxVoices;
        minInterval = builder.minInterval;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** One of the sounds drawn at the launches. */
    public static final class Variant {
        private final String name;
        private float weight = 1;
        private float volume = 1;
        private float pitch = 1;

        private Variant(String name) {
            this.name = name;
        }

        private Variant(Variant other) {
            name = other.name;
            weight = other.weight;
            volume = other.volume;
            pitch = other.pitch;
        }

        /** The name of its sound in the resources. */
        public String name() { return name; }

        /** Its chance to be drawn against those of the others, above 0; 1 by default. */
        public float weight() { return weight; }

        /** Multiplies the volume of the sound; 1 by default. */
        public float volume() { return volume; }

        /** Multiplies the pitch of the sound; 1 by default. */
        public float pitch() { return pitch; }
    }

    /** One at least, in their order; read-only. */
    public List<Variant> variants() { return variants; }

    /** Which variant the next launch plays; {@link ESoundOrder#RANDOM} by default. */
    public ESoundOrder order() { return order; }

    /** The volume is drawn from this one to {@link #maxVolume}, and multiplies the one of the launch. */
    public float minVolume() { return minVolume; }

    public float maxVolume() { return maxVolume; }

    /** The pitch is drawn from this one to {@link #maxPitch}, and multiplies the one of the launch. */
    public float minPitch() { return minPitch; }

    public float maxPitch() { return maxPitch; }

    /** The node of the gain tree of a launch that names none, {@code null} when it is not given. */
    public String node() { return node; }

    /** The priority of a launch that gives none, {@code null} when it is not given. */
    public ESoundPriority priority() { return priority; }

    /** The range of a launch that gives none, in units; 0 when it is not given. */
    public float range() { return range; }

    /** The full volume radius of a launch that gives none, in units; 0 by default. */
    public float fullVolumeRadius() { return fullVolumeRadius; }

    /** The falloff of a launch that gives none, {@code null} when it is not given. */
    public ISoundFalloff falloff() { return falloff; }

    /** The pan width of a launch that gives none, in units; 0 when it is not given. */
    public float panWidth() { return panWidth; }

    /** How many of this sound are heard at once at most, 0 for no limit. */
    public int maxVoices() { return maxVoices; }

    /**
     * The time between two launches of this sound, in real seconds: one that comes sooner is ignored; 0 for no limit.
     * For short sounds: a loop always starts ({@link #maxVoices} limits loops).
     */
    public float minInterval() { return minInterval; }

    /**
     * Builds a description from one variant at least. Every setter refuses a value that means nothing
     * ({@link IllegalArgumentException}).
     */
    public static final class Builder {
        private final List<Variant> variants = new ArrayList<>();
        private ESoundOrder order = ESoundOrder.RANDOM;
        private float minVolume = 1;
        private float maxVolume = 1;
        private float minPitch = 1;
        private float maxPitch = 1;
        private String node;
        private ESoundPriority priority;
        private float range;
        private float fullVolumeRadius;
        private ISoundFalloff falloff;
        private float panWidth;
        private int maxVoices;
        private float minInterval;

        private Builder() {}

        /** Adds the sound of this name, one of a file: not another description. */
        public Builder variant(String name) {
            if (name.isEmpty())
                throw new IllegalArgumentException("a variant is the name of a sound");
            variants.add(new Variant(name));
            return this;
        }

        /** The weight of the last variant added, above 0. */
        public Builder variantWeight(float weight) {
            last().weight = CheckAboveZero(weight);
            return this;
        }

        /** The volume of the last variant added, from 0. */
        public Builder variantVolume(float volume) {
            last().volume = CheckFromZero(volume);
            return this;
        }

        /** The pitch of the last variant added, above 0. */
        public Builder variantPitch(float pitch) {
            last().pitch = CheckAboveZero(pitch);
            return this;
        }

        private Variant last() {
            if (variants.isEmpty())
                throw new IllegalStateException("No variant added yet");
            return variants.get(variants.size() - 1);
        }

        public Builder order(ESoundOrder order) {
            this.order = Objects.requireNonNull(order, "The order of the variants");
            return this;
        }

        /** From 0 (1: as recorded): the same value twice for a volume that does not vary. */
        public Builder volume(float min, float max) {
            CheckOrder(CheckFromZero(min), CheckFromZero(max));
            minVolume = min;
            maxVolume = max;
            return this;
        }

        /** Above 0 (1: as recorded): the same value twice for a pitch that does not vary. */
        public Builder pitch(float min, float max) {
            CheckOrder(CheckAboveZero(min), CheckAboveZero(max));
            minPitch = min;
            maxPitch = max;
            return this;
        }

        public Builder node(String node) {
            this.node = Objects.requireNonNull(node, "The node");
            return this;
        }

        public Builder priority(ESoundPriority priority) {
            this.priority = Objects.requireNonNull(priority, "The priority");
            return this;
        }

        /** In units, above 0. */
        public Builder range(float distance) {
            range = CheckAboveZero(distance);
            return this;
        }

        /** In units, from 0. */
        public Builder fullVolumeRadius(float distance) {
            fullVolumeRadius = CheckFromZero(distance);
            return this;
        }

        public Builder falloff(ISoundFalloff falloff) {
            this.falloff = Objects.requireNonNull(falloff, "The falloff");
            return this;
        }

        /** In units, above 0. */
        public Builder panWidth(float distance) {
            panWidth = CheckAboveZero(distance);
            return this;
        }

        /** 1 at least. */
        public Builder maxVoices(int voices) {
            if (voices < 1)
                throw new IllegalArgumentException("expected 1 or more, got " + voices);
            maxVoices = voices;
            return this;
        }

        /** In real seconds, from 0. */
        public Builder minInterval(float seconds) {
            minInterval = CheckFromZero(seconds);
            return this;
        }

        /** @throws IllegalStateException without variant */
        public SoundDescription build() {
            last();
            return new SoundDescription(this);
        }

        static float CheckFromZero(float value) {
            if (!(value >= 0) || Float.isInfinite(value))
                throw new IllegalArgumentException("expected a number from 0, got " + value);
            return value;
        }

        static float CheckAboveZero(float value) {
            if (!(value > 0) || Float.isInfinite(value))
                throw new IllegalArgumentException("expected a number above 0, got " + value);
            return value;
        }

        private static void CheckOrder(float min, float max) {
            if (min > max)
                throw new IllegalArgumentException("expected the lowest value first, got " + min + " then " + max);
        }
    }
}
