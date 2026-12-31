package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.internal.EntityWorlds;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.graphics.particles.internal.ParticleSystems;
import io.github.mightycode.mightylib.graphics.particles.internal.ParticlesAccess;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandException;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Option;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.decimal;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.oneOf;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The 2D particles of the engine: their groups (alive, capacity, peak, refused), an effect tried without code
public final class ParticlesGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "particles";
    private static final String IN = "in";
    // Groups named one per line by the message (all in the data)
    private static final int LISTED_IN_MESSAGE = 40;

    // Holds the effects it loaded: the particles alive draw them
    private static final String OWNER = "command particles";

    private final Supplier<Engine> engine;
    private final Supplier<Resources> resources;

    public ParticlesGenCom() {
        this(Views::engine, () -> Views.engine().resources());
    }

    // The engine and the resources, read when the command runs (tests give their own)
    ParticlesGenCom(Supplier<Engine> engine, Supplier<Resources> resources) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The 2D particles: their groups by effect and emitter, alive, capacity, refused; an effect tried");
        this.engine = Objects.requireNonNull(engine, "engine");
        this.resources = Objects.requireNonNull(resources, "resources");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.option(Option.of(IN, "The particles of this name (a world of entities gives its own), all of them to "
                        + "list and the last ones made to burst without it").value("name", oneOf(this::names)))
                .executes("The groups of particles in their drawing order: alive, capacity, peak, refused", this::list)
                .then(literal("burst", "Plays an effect once at a point of the world")
                        .then(argument("effect", suggest(this::effects), "The name of a particle effect, loaded first if nothing "
                                + "did, then kept")
                                .then(argument("x", decimal(), "Units of the world")
                                        .then(argument("y", decimal(), "Units of the world, downwards")
                                                .executes(this::burst)))));
    }

    private ParticleSystems systems() {
        return ParticleSystems.of(engine.get());
    }

    private List<String> names() {
        List<String> names = new ArrayList<>();
        for (Particles2D particles : systems().systems())
            names.add(particles.name());
        return names;
    }

    private List<String> effects() {
        Resources read = resources.get();
        return read == null ? List.of() : read.getResourceNames(ParticleEffectData.class);
    }

    private CommandResult list(CommandContext context) {
        List<Particles2D> listed = context.has(IN) ? List.of(named(context.get(IN))) : systems().systems();
        JSONArray array = new JSONArray();
        StringBuilder message = new StringBuilder();
        int[] lines = new int[1];
        for (Particles2D particles : listed) {
            JSONArray groups = new JSONArray();
            if (message.length() > 0)
                message.append('\n');
            message.append(String.format(Locale.ROOT, "%s: %d alive in %d groups, %d streams, %d drawn, %d refused, "
                            + "step %.3f ms", particles.name(), particles.aliveCount(), particles.poolCount(),
                    particles.streamCount(), particles.drawnCount(), particles.refusedCount(),
                    particles.simulationNanos() / 1e6));
            ParticlesAccess.particles().visitGroups(particles, (effect, emitter, layer, depth, space, alive, capacity,
                                                                peak, refused) -> {
                groups.put(new JSONObject().put("effect", effect).put("emitter", emitter).put("layer", layer)
                        .put("depth", depth).put("space", space).put("alive", alive).put("capacity", capacity)
                        .put("peak", peak).put("refused", refused));
                if (++lines[0] <= LISTED_IN_MESSAGE)
                    message.append(String.format(Locale.ROOT, "%n  %s.%s: layer %d, depth %s, %s, %d of %d (peak %d%s)",
                            effect, emitter, layer, depth, space, alive, capacity, peak,
                            refused > 0 ? ", " + refused + " refused" : "").replace("\r\n", "\n"));
            });
            array.put(new JSONObject().put("name", particles.name()).put("alive", particles.aliveCount())
                    .put("streams", particles.streamCount()).put("drawn", particles.drawnCount())
                    .put("refused", particles.refusedCount()).put("simulationMs", particles.simulationNanos() / 1e6)
                    .put("groups", groups));
        }
        JSONObject data = new JSONObject().put("particles", array);
        if (array.isEmpty())
            return CommandResult.ok("No particles", data);
        if (lines[0] > LISTED_IN_MESSAGE)
            message.append("\n... ").append(lines[0] - LISTED_IN_MESSAGE).append(" more in the data");
        return CommandResult.ok(message.toString(), data);
    }

    private CommandResult burst(CommandContext context) {
        String name = context.get("effect");
        Resources read = resources.get();
        if (read == null || !read.isExistingResource(ParticleEffectData.class, name))
            throw new CommandException("No particle effect " + name);
        ParticleEffectData effect = read.getResource(ParticleEffectData.class, name);
        String in = context.getOr(IN, null);
        // Refused at once without particles, whatever the loading
        target(in);
        float x = ((Double) context.get("x")).floatValue();
        float y = ((Double) context.get("y")).floatValue();
        if (effect.isLoaded() || effect.hasFailed())
            return play(effect, in, x, y);

        read.reference(ParticleEffectData.class, name, OWNER);
        CompletableFuture<CommandResult> future = new CompletableFuture<>();
        commands().addTickTask(() -> {
            if (future.isDone())
                return true;
            // With the textures it names: a worker gives the effect before them
            if (!effect.isLoaded() && !effect.hasFailed())
                return false;

            try {
                // The particles of now: those of the command may have left with their scene
                future.complete(play(effect, in, x, y));
            } catch (CommandException e) {
                future.complete(CommandResult.error(e.getMessage()));
            }
            return true;
        });
        return CommandResult.later(future);
    }

    private CommandResult play(ParticleEffectData effect, String in, float x, float y) {
        Particles2D particles = target(in);
        int before = particles.aliveCount();
        try {
            particles.burst(effect, x, y);
        } catch (IllegalArgumentException e) {
            throw new CommandException("Not played: " + e.getMessage());
        }
        // Not the births: a full emitter refuses some, or replaces its oldest
        int added = particles.aliveCount() - before;
        return CommandResult.ok("Played at " + x + ", " + y + " in " + particles.name() + ": " + added
                        + " more particles alive",
                new JSONObject().put("effect", effect.getDataName()).put("in", particles.name()).put("added", added));
    }

    // Null for the last ones
    private Particles2D target(String name) {
        return name == null ? last() : named(name);
    }

    private Particles2D named(String name) {
        Particles2D particles = systems().find(name);
        if (particles == null)
            throw new CommandException("No particles named " + name);
        return particles;
    }

    // The last ones made, else those of the last world of entities, made now
    private Particles2D last() {
        List<Particles2D> systems = systems().systems();
        if (!systems.isEmpty())
            return systems.get(systems.size() - 1);
        List<EntityWorld> worlds = EntityWorlds.of(engine.get()).worlds();
        if (worlds.isEmpty())
            throw new CommandException("No particles nor world of entities to play it in");
        return worlds.get(worlds.size() - 1).particles();
    }
}
