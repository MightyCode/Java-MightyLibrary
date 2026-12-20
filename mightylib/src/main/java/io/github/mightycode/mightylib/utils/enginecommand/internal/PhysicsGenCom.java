package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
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
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Option;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.decimal;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.oneOf;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The arcade worlds of the engine: list (with their clock), bodies, queries of a box, debug drawing; a world pauses
// with its clock
public final class PhysicsGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "physics";
    private static final String WORLD = "world";
    private static final String CATEGORIES = "categories";

    private final Supplier<ArcadeWorlds> worlds;

    public PhysicsGenCom() {
        this(() -> ArcadeWorlds.of(Views.engine()));
    }

    // The worlds of the engine, read when the command runs (tests give their own)
    PhysicsGenCom(Supplier<ArcadeWorlds> worlds) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The arcade physics worlds: list, clocks, bodies, queries, debug drawing");
        this.worlds = Objects.requireNonNull(worlds, "worlds");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("The worlds alive of the engine", context -> list())
                .then(literal("bodies", "The bodies of the worlds, in JSON")
                        .then(world("The bodies of every world, or of this one", this::bodies)))
                .then(literal("query", "The bodies of a box and whether it is free in the grid (fits)")
                        .option(Option.of(WORLD, "The world queried, needed when there are several")
                                .value("name", oneOf(() -> namesOf(worlds.get().worlds()))))
                        .then(argument("x", decimal(), "Left side, in units")
                                .then(argument("y", decimal(), "Top side, in units")
                                        .then(argument("width", decimal(), "Width, in units")
                                                .then(argument("height", decimal(), "Height, in units")
                                                        .executes("Bodies of every category", this::query)
                                                        .then(argument(CATEGORIES, suggest(this::categoryNames),
                                                                "Names of the categories looked for, all without them")
                                                                .variadic()
                                                                .executes("Bodies of these categories",
                                                                        this::query)))))))
                .then(literal("draw", "Debug drawing of the worlds (their scene calls debugDraw)")
                        .then(literal("on", "Draw the bodies and the cells around them")
                                .then(world("Drawing on for every world, or this one", context -> apply(context,
                                        world -> world.setDebugDrawEnabled(true), "Drawing on"))))
                        .then(literal("off", "Draw nothing")
                                .then(world("Drawing off for every world, or this one", context -> apply(context,
                                        world -> world.setDebugDrawEnabled(false), "Drawing off")))));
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
            message.append("\n").append(world.name()).append(": ").append(data.getInt("bodies")).append(" bodies")
                    .append(", clock ").append(data.getString("clock"));
            if (data.getBoolean("paused"))
                message.append(" paused");
            if (data.getBoolean("frozen"))
                message.append(" frozen");
            if (data.getFloat("scale") != 1f)
                message.append(" x").append(data.getFloat("scale"));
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

    private CommandResult query(CommandContext context) {
        ArcadeWorld2D world = queried(context);
        float x = context.<Double>get("x").floatValue();
        float y = context.<Double>get("y").floatValue();
        float width = context.<Double>get("width").floatValue();
        float height = context.<Double>get("height").floatValue();
        int mask = CollisionCategories.ALL_BITS;
        if (context.has(CATEGORIES)) {
            CollisionCategories categories = world.collisionCategories();
            mask = 0;
            for (String name : context.<String>getList(CATEGORIES)) {
                if (!categories.has(name))
                    throw new CommandException("Unknown category " + name + " of " + world.name() + " (categories: "
                            + String.join(", ", categories.names()) + ")");
                mask |= categories.bit(name);
            }
        }

        boolean fits;
        List<ArcadeBody> found = new ArrayList<>();
        try {
            fits = world.fits(x, y, width, height);
            world.bodiesIn(x, y, width, height, mask, null, found);
        } catch (IllegalArgumentException e) {
            throw new CommandException(e.getMessage());
        }

        JSONArray bodies = new JSONArray();
        StringBuilder names = new StringBuilder();
        for (ArcadeBody body : found) {
            JSONObject data = new JSONObject().put("index", body.world().bodies().indexOf(body))
                    .put("role", body.role().name());
            if (body.name() != null)
                data.put("name", body.name());
            bodies.put(data);
            names.append(names.length() == 0 ? ": " : ", ")
                    .append(body.name() != null ? body.name() : "#" + data.getInt("index"));
        }
        String message = world.name() + ": " + found.size() + (found.size() == 1 ? " body" : " bodies") + names
                + (fits ? "; free in the grid" : "; overlaps a solid cell");
        return CommandResult.ok(message, new JSONObject().put("world", world.name()).put("fits", fits)
                .put("bodies", bodies));
    }

    // The world named by --world, else the only one
    private ArcadeWorld2D queried(CommandContext context) {
        if (context.has(WORLD))
            return targets(context).get(0);

        List<ArcadeWorld2D> alive = worlds.get().worlds();
        if (alive.isEmpty())
            throw new CommandException("No world");
        if (alive.size() > 1)
            throw new CommandException(alive.size() + " worlds: name one with --world ("
                    + String.join(", ", namesOf(alive)) + ")");
        return alive.get(0);
    }

    // The categories of every world, for the completion
    private List<String> categoryNames() {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        for (ArcadeWorld2D world : worlds.get().worlds())
            names.addAll(world.collisionCategories().names());
        return new ArrayList<>(names);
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

    private static List<String> namesOf(List<ArcadeWorld2D> worlds) {
        List<String> names = new ArrayList<>();
        for (ArcadeWorld2D world : worlds)
            names.add(world.name());
        return names;
    }
}
