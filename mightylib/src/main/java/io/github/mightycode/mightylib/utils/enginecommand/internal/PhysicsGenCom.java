package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.internal.ArcadeWorlds;
import io.github.mightycode.mightylib.physics.arcade.internal.PhysicsAccess;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandException;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.ICommandHandler;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.integer;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.oneOf;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The arcade worlds of the engine: list, bodies, debug drawing, pause and steps one by one
public final class PhysicsGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "physics";
    private static final String WORLD = "world";

    private final Supplier<ArcadeWorlds> worlds;

    public PhysicsGenCom() {
        this(() -> ArcadeWorlds.of(Views.engine()));
    }

    // The worlds of the engine, read when the command runs (tests give their own)
    PhysicsGenCom(Supplier<ArcadeWorlds> worlds) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The arcade physics worlds: list, bodies, debug drawing, pause and steps one by one");
        this.worlds = Objects.requireNonNull(worlds, "worlds");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("The worlds alive of the engine", context -> list())
                .then(literal("bodies", "The bodies of the worlds, in JSON")
                        .then(world("The bodies of every world, or of this one", this::bodies)))
                .then(literal("draw", "Debug drawing of the worlds (their scene calls debugDraw)")
                        .then(literal("on", "Draw the bodies and the cells around them")
                                .then(world("Drawing on for every world, or this one", context -> apply(context,
                                        world -> world.setDebugDrawEnabled(true), "Drawing on"))))
                        .then(literal("off", "Draw nothing")
                                .then(world("Drawing off for every world, or this one", context -> apply(context,
                                        world -> world.setDebugDrawEnabled(false), "Drawing off")))))
                .then(literal("pause", "Pause the worlds: their step does nothing")
                        .then(world("Pause every world, or this one", context -> apply(context,
                                world -> PhysicsAccess.arcadeWorld().setPaused(world, true), "Paused"))))
                .then(literal("resume", "Resume the worlds paused")
                        .then(world("Resume every world, or this one", context -> apply(context,
                                world -> PhysicsAccess.arcadeWorld().setPaused(world, false), "Resumed"))))
                .then(literal("step", "While paused, let the next steps of the game run, then pause again")
                        .then(argument("count", integer(1, 100_000), "Steps to run, 1 by default")
                                .optional()
                                .executes("Run the next steps of every world paused", this::step)
                                .then(world("Run the next steps of every world paused, or of this one",
                                        this::step))));
    }

    // The optional argument naming a world, completed with the names of the worlds alive
    private CommandNode world(String description, ICommandHandler handler) {
        return argument(WORLD, oneOf(() -> namesOf(worlds.get().worlds())), "Name of a world, every world without it")
                .optional()
                .executes(description, handler);
    }

    // The world named by the argument, or every world
    private List<ArcadeWorld2D> targets(CommandContext context) {
        if (!context.has(WORLD))
            return worlds.get().worlds();

        String name = context.get(WORLD);
        ArcadeWorld2D world = worlds.get().find(name);
        if (world == null)
            throw new CommandException("No world " + name);
        return List.of(world);
    }

    private CommandResult list() {
        List<ArcadeWorld2D> alive = worlds.get().worlds();
        JSONArray array = new JSONArray();
        StringBuilder message = new StringBuilder().append(alive.size()).append(alive.size() == 1 ? " world" : " worlds");
        for (ArcadeWorld2D world : alive) {
            JSONObject data = PhysicsAccess.arcadeWorld().describe(world);
            array.put(data);
            message.append("\n").append(world.name()).append(": ").append(data.getInt("bodies")).append(" bodies");
            if (data.getBoolean("paused"))
                message.append(", paused");
            if (data.getBoolean("draw"))
                message.append(", drawn");
        }
        return CommandResult.ok(message.toString(), new JSONObject().put("worlds", array));
    }

    private CommandResult bodies(CommandContext context) {
        List<ArcadeWorld2D> targets = targets(context);
        JSONArray array = new JSONArray();
        int count = 0;
        for (ArcadeWorld2D world : targets) {
            JSONArray bodies = PhysicsAccess.arcadeWorld().describeBodies(world);
            count += bodies.length();
            array.put(PhysicsAccess.arcadeWorld().describe(world).put("bodies", bodies));
        }
        return CommandResult.ok(count + " bodies in " + targets.size() + (targets.size() == 1 ? " world" : " worlds"),
                new JSONObject().put("worlds", array));
    }

    private CommandResult apply(CommandContext context, Consumer<ArcadeWorld2D> action, String done) {
        List<ArcadeWorld2D> targets = targets(context);
        JSONArray names = new JSONArray();
        for (ArcadeWorld2D world : targets) {
            action.accept(world);
            names.put(world.name());
        }
        return CommandResult.ok(done + ": " + (targets.isEmpty() ? "no world" : String.join(", ", namesOf(targets))),
                new JSONObject().put("worlds", names));
    }

    private CommandResult step(CommandContext context) {
        int count = context.getOr("count", 1);
        List<ArcadeWorld2D> paused = new ArrayList<>();
        for (ArcadeWorld2D world : targets(context)) {
            if (PhysicsAccess.arcadeWorld().isPaused(world)) {
                PhysicsAccess.arcadeWorld().allowSteps(world, count);
                paused.add(world);
            }
        }
        if (paused.isEmpty())
            return CommandResult.error("No world paused: physics pause first");

        return CommandResult.ok(count + (count == 1 ? " step" : " steps") + " allowed: "
                + String.join(", ", namesOf(paused)), new JSONObject().put("count", count));
    }

    private static List<String> namesOf(List<ArcadeWorld2D> worlds) {
        List<String> names = new ArrayList<>();
        for (ArcadeWorld2D world : worlds)
            names.add(world.name());
        return names;
    }
}
