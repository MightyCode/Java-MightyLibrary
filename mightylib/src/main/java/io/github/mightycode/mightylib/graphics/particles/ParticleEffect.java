package io.github.mightycode.mightylib.graphics.particles;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What a particle effect is made of: one or several named emitters, played together. Read from a file or built by
 * the code ({@link #builder()}), then given to the particles as a resource. Immutable.
 */
public final class ParticleEffect {
    private final List<String> names;
    private final List<ParticleEmitter> emitters;
    // Whether another emitter names it as its follow-up, by index
    private final boolean[] followUp;
    private final int[] then;
    // The emitter whose image each one draws
    private final int[] images;

    private ParticleEffect(Map<String, ParticleEmitter> byName) {
        names = List.copyOf(byName.keySet());
        emitters = List.copyOf(byName.values());
        followUp = new boolean[names.size()];
        then = new int[names.size()];
        for (int i = 0; i < then.length; ++i) {
            String next = emitters.get(i).then();
            then[i] = next == null ? -1 : names.indexOf(next);
            if (next != null && then[i] < 0)
                throw new IllegalArgumentException("the emitter " + names.get(i) + " names an unknown emitter as its "
                        + "follow-up: " + next + " (emitters: " + String.join(", ", names) + ")");
            if (then[i] >= 0)
                followUp[then[i]] = true;
        }
        for (int i = 0; i < then.length; ++i) {
            // A chain longer than the emitters comes back on itself
            int steps = 0;
            for (int next = then[i]; next >= 0; next = then[next]) {
                if (++steps > then.length)
                    throw new IllegalArgumentException("the follow-ups of the emitter " + names.get(i)
                            + " come back on themselves: a chain of follow-ups ends");
            }
            if (followUp[i] && emitters.get(i).burst().max() < 0.5f)
                throw new IllegalArgumentException("the emitter " + names.get(i) + " is a follow-up: it starts by its "
                        + "burst, and has none");
            if (followUp[i] && emitters.get(i).rate() > 0)
                throw new IllegalArgumentException("the emitter " + names.get(i) + " is a follow-up: it starts by its "
                        + "burst alone, and has a rate");
        }
        images = new int[then.length];
        for (int i = 0; i < images.length; ++i)
            images[i] = findImage(i);
    }

    // Itself when it has an image, else the first emitter with one, in their order, that it follows; the chains of
    // follow-ups end
    private int findImage(int index) {
        if (hasImage(index))
            return index;
        for (int i = 0; i < then.length; ++i) {
            if (then[i] != index)
                continue;
            int image = findImage(i);
            if (hasImage(image))
                return image;
        }
        return index;
    }

    private boolean hasImage(int index) {
        return emitters.get(index).texture() != null || emitters.get(index).animation() != null;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** The effect of one emitter, named {@code main}. */
    public static ParticleEffect of(ParticleEmitter emitter) {
        return builder().emitter("main", emitter).build();
    }

    public int emitterCount() {
        return emitters.size();
    }

    /** The names of the emitters, in their order. Read-only. */
    public List<String> names() {
        return names;
    }

    public String name(int index) {
        return names.get(index);
    }

    public ParticleEmitter emitter(int index) {
        return emitters.get(index);
    }

    /** {@code null} when no emitter has this name. */
    public ParticleEmitter emitter(String name) {
        int index = names.indexOf(name);
        return index < 0 ? null : emitters.get(index);
    }

    /** -1 when no emitter has this name. */
    public int indexOf(String name) {
        return names.indexOf(name);
    }

    /**
     * Whether another emitter names this one as its follow-up: it then starts where the particles of that one end,
     * never by itself.
     */
    public boolean isFollowUp(int index) {
        return followUp[index];
    }

    /**
     * The emitter whose image (texture, regions or clip) the emitter {@code index} draws: itself, or for a follow-up
     * without image, the one it follows.
     */
    public ParticleEmitter imageOf(int index) {
        return emitters.get(images[index]);
    }

    /** The index of the follow-up of emitter {@code index}, -1 without one. */
    public int then(int index) {
        return then[index];
    }

    @Override
    public boolean equals(Object other) {
        if (this == other)
            return true;
        if (!(other instanceof ParticleEffect))
            return false;
        ParticleEffect effect = (ParticleEffect) other;
        return names.equals(effect.names) && emitters.equals(effect.emitters);
    }

    @Override
    public int hashCode() {
        return Objects.hash(names, emitters);
    }

    @Override
    public String toString() {
        return "ParticleEffect" + names;
    }

    /** Builds a {@link ParticleEffect}. */
    public static final class Builder {
        private final Map<String, ParticleEmitter> emitters = new LinkedHashMap<>();

        private Builder() {}

        /** {@link #emitter(String, ParticleEmitter)} of an emitter built there. */
        public Builder emitter(String name, ParticleEmitter.Builder emitter) {
            return emitter(name, emitter.build());
        }

        /**
         * Adds an emitter, played after the ones before it.
         *
         * @throws IllegalArgumentException when the name is empty or already taken
         */
        public Builder emitter(String name, ParticleEmitter emitter) {
            if (name == null || name.isEmpty())
                throw new IllegalArgumentException("the name of an emitter expected, got " + name);
            Objects.requireNonNull(emitter, "emitter");
            if (emitters.putIfAbsent(name, emitter) != null)
                throw new IllegalArgumentException("two emitters named " + name);
            return this;
        }

        /** The names of the emitters added so far, in their order. Read-only. */
        public List<String> names() {
            return List.copyOf(emitters.keySet());
        }

        /**
         * @throws IllegalArgumentException when there is no emitter, when a follow-up is unknown, comes back on
         *                                  itself, has no burst or has a rate
         */
        public ParticleEffect build() {
            if (emitters.isEmpty())
                throw new IllegalArgumentException("an effect needs at least one emitter");
            return new ParticleEffect(emitters);
        }
    }
}
