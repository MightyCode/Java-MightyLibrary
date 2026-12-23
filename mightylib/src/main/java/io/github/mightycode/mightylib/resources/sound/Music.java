package io.github.mightycode.mightylib.resources.sound;

import io.github.mightycode.mightylib.sounds.ISoundStreamSource;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * What a music plays ({@link MusicData#music}): layers heard together to the sample, and named mixes, the volume of each
 * layer. Read from a file, or built by the code. Immutable.
 */
public final class Music {
    private final List<Layer> layers;
    // The volume of each layer, by the name of the mix
    private final Map<String, float[]> mixes;
    private final String startMix;
    private final float volume;
    private final String node;
    private final boolean loop;
    private final float fade;
    private final float mixFade;
    private final float bpm;
    private final float firstBeat;

    private Music(Builder builder) {
        layers = List.copyOf(builder.layers);
        mixes = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, Float>> mix : builder.mixes.entrySet()) {
            float[] volumes = new float[layers.size()];
            for (Map.Entry<String, Float> volume : mix.getValue().entrySet()) {
                int layer = layerIndex(volume.getKey());
                if (layer < 0)
                    throw new IllegalStateException("the mix " + mix.getKey() + " names an unknown layer: "
                            + volume.getKey());
                volumes[layer] = volume.getValue();
            }
            mixes.put(mix.getKey(), volumes);
        }
        startMix = builder.startMix;
        volume = builder.volume;
        node = builder.node;
        loop = builder.loop;
        fade = builder.fade;
        mixFade = builder.mixFade;
        bpm = builder.bpm;
        firstBeat = builder.firstBeat;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** One of the sounds heard together: a sound of the resources, or a stream made by the code. */
    public static final class Layer {
        private final String name;
        private final String sound;
        private final Supplier<ISoundStreamSource> source;

        private Layer(String name, String sound, Supplier<ISoundStreamSource> source) {
            this.name = name;
            this.sound = sound;
            this.source = source;
        }

        public String name() { return name; }

        /** The name of its sound in the resources, {@code null} for a stream made by the code. */
        public String sound() { return sound; }

        /** {@code null} for a sound of the resources. */
        public Supplier<ISoundStreamSource> source() { return source; }
    }

    /** One at least, in their order: the first one gives the length, the sample rate and the loop points. Read-only. */
    public List<Layer> layers() { return layers; }

    /** The place of this layer in {@link #layers}, -1 for an unknown one. */
    public int layerIndex(String layer) {
        for (int i = 0; i < layers.size(); ++i) {
            if (layers.get(i).name.equals(layer))
                return i;
        }
        return -1;
    }

    /** The names of the mixes, empty when every layer is always heard; read-only. */
    public List<String> mixes() { return List.copyOf(mixes.keySet()); }

    public boolean hasMix(String mix) { return mixes.containsKey(mix); }

    /**
     * The volume of a layer in a mix, 0 for a layer it does not name.
     *
     * @param mix   {@code null} for a music without mix: 1
     * @param layer its place in {@link #layers}
     * @throws IllegalArgumentException for an unknown mix
     */
    public float mixVolume(String mix, int layer) {
        Objects.checkIndex(layer, layers.size());
        if (mix == null)
            return 1;
        float[] volumes = mixes.get(mix);
        if (volumes == null)
            throw new IllegalArgumentException("Unknown mix: " + mix + " (known: " + mixes.keySet() + ")");
        return volumes[layer];
    }

    /** The mix heard first, {@code null} without mix. */
    public String startMix() { return startMix; }

    /** Multiplies the volume of every layer; 1 by default. */
    public float volume() { return volume; }

    /** The node of the gain tree, {@code null} when it is not given. */
    public String node() { return node; }

    /** True by default. */
    public boolean isLooping() { return loop; }

    /** How long this music takes to replace another one, in seconds; 1 by default. */
    public float fade() { return fade; }

    /** How long a change of mix takes, in seconds; 0.5 by default. */
    public float mixFade() { return mixFade; }

    /** The beats per minute, 0 when they are not given. */
    public float bpm() { return bpm; }

    /** Where the first beat is, in seconds from the start of the files; 0 by default. */
    public float firstBeat() { return firstBeat; }

    @Override
    public String toString() {
        List<String> names = new ArrayList<>();
        for (Layer layer : layers)
            names.add(layer.name);
        return "Music" + names + (mixes.isEmpty() ? "" : " mixes " + mixes.keySet());
    }

    /**
     * Builds a music from one layer at least. Every setter refuses a value that means nothing
     * ({@link IllegalArgumentException}).
     */
    public static final class Builder {
        private final List<Layer> layers = new ArrayList<>();
        private final Map<String, Map<String, Float>> mixes = new LinkedHashMap<>();
        private String startMix;
        private float volume = 1;
        private String node;
        private boolean loop = true;
        private float fade = 1;
        private float mixFade = 0.5f;
        private float bpm;
        private float firstBeat;

        private Builder() {}

        /**
         * Adds a sound of the resources, one of an audio file.
         *
         * @param layer its name in this music, for the mixes
         * @param sound its name in the resources
         */
        public Builder layer(String layer, String sound) {
            CheckName(sound, "the sound of a layer");
            return add(new Layer(layer, sound, null));
        }

        /**
         * Adds a stream made by the code: a generated music. Without end
         * ({@link ISoundStreamSource#ENDLESS}), all the layers must be.
         *
         * @param layer  its name in this music, for the mixes
         * @param source asked for a new stream at each loading, on any thread
         */
        public Builder layer(String layer, Supplier<ISoundStreamSource> source) {
            return add(new Layer(layer, null, Objects.requireNonNull(source, "The source of the layer")));
        }

        private Builder add(Layer layer) {
            CheckName(layer.name, "a layer");
            for (Layer other : layers) {
                if (other.name.equals(layer.name))
                    throw new IllegalArgumentException("two layers named " + layer.name);
            }
            layers.add(layer);
            return this;
        }

        /** A mix of this name, silent but for the layers given by {@link #mix(String, String, float)}. */
        public Builder mix(String mix) {
            mixes.computeIfAbsent(CheckName(mix, "a mix"), name -> new LinkedHashMap<>());
            return this;
        }

        /**
         * The volume of a layer in a mix, 0 for the layers not given.
         *
         * @param volume from 0 (1: as recorded)
         */
        public Builder mix(String mix, String layer, float volume) {
            CheckName(layer, "a layer");
            SoundDescription.Builder.CheckFromZero(volume);
            mix(mix);
            mixes.get(mix).put(layer, volume);
            return this;
        }

        /** The mix heard first: needed as soon as there are mixes. */
        public Builder startMix(String mix) {
            startMix = CheckName(mix, "a mix");
            return this;
        }

        /** From 0 (1: as recorded). */
        public Builder volume(float volume) {
            this.volume = SoundDescription.Builder.CheckFromZero(volume);
            return this;
        }

        public Builder node(String node) {
            this.node = CheckName(node, "a node");
            return this;
        }

        public Builder loop(boolean loop) {
            this.loop = loop;
            return this;
        }

        /** In seconds, from 0: how long this music takes to replace another one. */
        public Builder fade(float seconds) {
            fade = SoundDescription.Builder.CheckFromZero(seconds);
            return this;
        }

        /** In seconds, from 0: how long a change of mix takes. */
        public Builder mixFade(float seconds) {
            mixFade = SoundDescription.Builder.CheckFromZero(seconds);
            return this;
        }

        /** Above 0. */
        public Builder bpm(float beatsPerMinute) {
            bpm = SoundDescription.Builder.CheckAboveZero(beatsPerMinute);
            return this;
        }

        /** In seconds, from 0. */
        public Builder firstBeat(float seconds) {
            firstBeat = SoundDescription.Builder.CheckFromZero(seconds);
            return this;
        }

        /**
         * @throws IllegalStateException without layer, for a mix of an unknown layer, an unknown first mix, or none
         *                               among mixes
         */
        public Music build() {
            if (layers.isEmpty())
                throw new IllegalStateException("a music has one layer at least");
            if (startMix == null && !mixes.isEmpty())
                throw new IllegalStateException("the mix heard first is not given (among " + mixes.keySet() + ")");
            if (startMix != null && !mixes.containsKey(startMix))
                throw new IllegalStateException("the mix heard first is unknown: " + startMix + " (known: "
                        + mixes.keySet() + ")");
            return new Music(this);
        }

        private static String CheckName(String name, String what) {
            if (name.isEmpty())
                throw new IllegalArgumentException("expected the name of " + what + ", got an empty one");
            return name;
        }
    }
}
