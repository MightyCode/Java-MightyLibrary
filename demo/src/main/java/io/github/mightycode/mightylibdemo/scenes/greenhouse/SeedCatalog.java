package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.services.IEngineService;
import io.github.mightycode.mightylib.services.ServiceKey;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The seeds of an engine: those of the game, then those its mods add as it starts, around this service
 * (EngineRegistry.services, wrap). A mod may also be told of the harvests, and write a line in the sheet of a bed.
 */
public final class SeedCatalog implements IEngineService {
    public static final ServiceKey<SeedCatalog> KEY =
            ServiceKey.of(Identifier.of(GreenhouseGame.NAMESPACE, "seeds"), SeedCatalog.class);

    private final List<Seed> seeds = new ArrayList<>();
    private final List<Seed> seedsView = Collections.unmodifiableList(seeds);
    private final List<Consumer<Seed>> harvests = new ArrayList<>();
    private final List<Function<Seed, String>> notes = new ArrayList<>();

    private SeedCatalog() {}

    /** With the four seeds of the game. */
    public static SeedCatalog OfTheGame() {
        return new SeedCatalog().add(Seed.LETTUCE).add(Seed.CARROT).add(Seed.TOMATO).add(Seed.PUMPKIN);
    }

    // ---- For a mod, as the engine starts ----

    /** @throws IllegalArgumentException if a seed has this identifier */
    public SeedCatalog add(Seed seed) {
        if (find(seed.identifier()).isKnown())
            throw new IllegalArgumentException("Two seeds " + seed);
        seeds.add(seed);
        return this;
    }

    /** Told each seed harvested, in any game of this engine. */
    public SeedCatalog onHarvest(Consumer<Seed> listener) {
        harvests.add(Objects.requireNonNull(listener, "listener"));
        return this;
    }

    /** Gives a line for the sheet of a bed where this seed is planted, empty for none. */
    public SeedCatalog addNote(Function<Seed, String> note) {
        notes.add(Objects.requireNonNull(note, "note"));
        return this;
    }

    // ---- For the game ----

    /** In the order they were added, never empty; read-only. */
    public List<Seed> seeds() { return seedsView; }

    /** The seed with this identifier; one that is not known ({@link Seed#isKnown}) when no plugin brings it. */
    public Seed find(Identifier identifier) {
        for (Seed seed : seeds) {
            if (seed.identifier().equals(identifier))
                return seed;
        }
        return Seed.Unknown(identifier);
    }

    void harvested(Seed seed) {
        for (Consumer<Seed> listener : harvests)
            listener.accept(seed);
    }

    String notes(Seed seed) {
        StringBuilder text = new StringBuilder();
        for (Function<Seed, String> note : notes) {
            String line = note.apply(seed);
            if (!line.isEmpty())
                text.append(text.length() == 0 ? "" : ", ").append(line);
        }
        return text.toString();
    }
}
