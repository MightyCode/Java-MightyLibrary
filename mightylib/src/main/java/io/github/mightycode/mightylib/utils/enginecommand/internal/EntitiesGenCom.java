package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.entities.EntityStates;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.entities.internal.EntitiesAccess;
import io.github.mightycode.mightylib.entities.internal.EntityWorlds;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.saves.internal.SavedJson;
import io.github.mightycode.mightylib.scheduling.Scheduler;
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
import java.util.Set;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.decimal;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.oneOf;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.word;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The entity worlds of the engine: entities, their links and states, signals sent by hand, debug drawing
public final class EntitiesGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "entities";
    private static final String WORLD = "world";
    private static final String ENTITY = "entity";
    // Entities named one per line by the message of list (all in the data)
    private static final int LISTED_IN_MESSAGE = 40;

    private final Supplier<EntityWorlds> worlds;

    public EntitiesGenCom() {
        this(() -> EntityWorlds.of(Views.engine()));
    }

    // The worlds of the engine, read when the command runs (tests give their own)
    EntitiesGenCom(Supplier<EntityWorlds> worlds) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The entity worlds: entities, links, persistent states, signals sent by hand, debug drawing");
        this.worlds = Objects.requireNonNull(worlds, "worlds");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("The worlds alive of the engine", context -> list())
                .then(literal("list", "The entities of the worlds, filtered")
                        .option(worldOption())
                        .option(Option.of("type", "Keep the entities of this class or of a subclass (simple name)")
                                .value("type", word()))
                        .option(Option.of("name", "Keep the entities of this name").value("name", word()))
                        .option(Option.of("map", "Keep the entities made from this map").value("map", word()))
                        .option(Option.of("area", "Keep the entities that overlap this area, units")
                                .value("x", decimal()).value("y", decimal())
                                .value("width", decimal(0, Double.MAX_VALUE))
                                .value("height", decimal(0, Double.MAX_VALUE)))
                        .executes("Find entities by type, name, map or area", this::entities))
                .then(literal("info", "An entity: box, layer, components, carrier, links, state, pending actions")
                        .then(entity().option(worldOption())
                                .executes("Everything about one entity", this::info)))
                .then(literal("signal", "Queue a signal to an entity, delivered at the next update of its world")
                        .then(entity().option(worldOption())
                                .then(argument("signal", word(), "Name of the signal")
                                        .executes("Send the signal without value", this::signal)
                                        .then(argument("value", word(),
                                                "true, false, an integer, a decimal, else a string")
                                                .executes("Send the signal with a value", this::signal)))))
                .then(literal("state", "The persistent states of a world")
                        .option(worldOption())
                        .executes("The maps and the entities that have a state", this::states)
                        .then(literal("reset", "Forget the values of a map and of its entities (the room as new)")
                                .then(argument("map", suggest(this::mapNames), "Name of the map")
                                        .executes("Reset a map", this::reset)))
                        .then(argument("map", suggest(this::mapNames), "Name of a map")
                                .executes("The values of a map and of its entities", this::states)))
                .then(literal("draw", "Debug drawing of the worlds (their scene calls debugDraw)")
                        .then(literal("on", "Draw the boxes, the links, the carried entities and the active area")
                                .then(worldArgument("Drawing on for every world, or this one",
                                        context -> draw(context, true))))
                        .then(literal("off", "Draw nothing")
                                .then(worldArgument("Drawing off for every world, or this one",
                                        context -> draw(context, false)))));
    }

    private Option worldOption() {
        return Option.of(WORLD, "The world, every world without it").value("world", oneOf(this::worldNames));
    }

    private CommandNode worldArgument(String description, ICommandHandler handler) {
        return argument(WORLD, oneOf(this::worldNames), "Name of a world, every world without it")
                .optional()
                .executes(description, handler);
    }

    private CommandNode entity() {
        return argument(ENTITY, suggest(this::entityNames), "Identifier (map#id) or name of an entity");
    }

    private List<String> worldNames() {
        List<String> names = new ArrayList<>();
        for (EntityWorld world : worlds.get().worlds())
            names.add(world.name());
        return names;
    }

    private Set<String> entityNames() {
        Set<String> names = new LinkedHashSet<>();
        for (EntityWorld world : worlds.get().worlds()) {
            for (Entity entity : world.entities()) {
                if (entity.id() != null)
                    names.add(entity.id().toString());
                if (!entity.name().isEmpty())
                    names.add(entity.name());
            }
        }
        return names;
    }

    private Set<String> mapNames() {
        Set<String> names = new LinkedHashSet<>();
        for (EntityWorld world : worlds.get().worlds()) {
            names.addAll(world.states().maps().keySet());
            names.addAll(world.states().tiles().keySet());
            for (EntityId id : world.states().entities().keySet())
                names.add(id.map());
            for (EntityId id : world.states().removedForGood())
                names.add(id.map());
        }
        return names;
    }

    // The world named by the option or argument, or every world
    private List<EntityWorld> targets(CommandContext context) {
        if (!context.has(WORLD))
            return worlds.get().worlds();
        String name = context.get(WORLD);
        EntityWorld world = worlds.get().find(name);
        if (world == null)
            throw new CommandException("No world " + name);
        return List.of(world);
    }

    // The one world of the command: the one named, else the only one
    private EntityWorld single(CommandContext context) {
        List<EntityWorld> targets = targets(context);
        if (targets.isEmpty())
            throw new CommandException("No entity world");
        if (targets.size() > 1)
            throw new CommandException("Several worlds: name one with --world (" + String.join(", ", worldNames())
                    + ")");
        return targets.get(0);
    }

    // The entity named by its identifier or its name, in the first world that has it
    private Entity findEntity(CommandContext context) {
        String text = context.get(ENTITY);
        EntityId id = null;
        try {
            id = EntityId.parse(text);
        } catch (IllegalArgumentException ignored) {
            // A name
        }
        for (EntityWorld world : targets(context)) {
            Entity entity = id != null ? world.find(id) : null;
            if (entity == null)
                entity = world.find(text);
            if (entity != null)
                return entity;
        }
        throw new CommandException("No entity " + text);
    }

    private CommandResult list() {
        List<EntityWorld> alive = worlds.get().worlds();
        JSONArray array = new JSONArray();
        StringBuilder message = new StringBuilder().append(alive.size()).append(alive.size() == 1 ? " world" : " worlds");
        for (EntityWorld world : alive) {
            int active = 0;
            for (Entity entity : world.entities()) {
                if (entity.isActive())
                    ++active;
            }
            JSONObject data = new JSONObject().put("name", world.name()).put("entities", world.size())
                    .put("active", active).put("signals", world.signals().pending())
                    .put("draw", world.isDebugDrawEnabled()).put("cellSize", world.cellSize());
            message.append("\n").append(world.name()).append(": ").append(world.size()).append(" entities, ")
                    .append(active).append(" active");
            if (world.hasActiveArea()) {
                data.put("activeArea", new JSONArray().put(world.activeAreaX()).put(world.activeAreaY())
                        .put(world.activeAreaWidth()).put(world.activeAreaHeight()));
                message.append(" (area ").append(Box(world.activeAreaX(), world.activeAreaY(),
                        world.activeAreaWidth(), world.activeAreaHeight())).append(')');
            }
            if (world.isDebugDrawEnabled())
                message.append(", drawn");
            array.put(data);
        }
        return CommandResult.ok(message.toString(), new JSONObject().put("worlds", array));
    }

    private CommandResult entities(CommandContext context) {
        String type = context.has("type") ? context.get("type") : null;
        String name = context.has("name") ? context.get("name") : null;
        String map = context.has("map") ? context.get("map") : null;
        List<Double> area = context.has("area") ? context.get("area") : null;
        JSONArray array = new JSONArray();
        StringBuilder lines = new StringBuilder();
        int count = 0;
        List<Entity> found = new ArrayList<>();
        for (EntityWorld world : targets(context)) {
            if (area != null)
                world.findIn(area.get(0).floatValue(), area.get(1).floatValue(), area.get(2).floatValue(),
                        area.get(3).floatValue(), found);
            else
                found = new ArrayList<>(world.entities());
            for (Entity entity : found) {
                if ((type != null && !IsOfType(entity, type)) || (name != null && !entity.name().equals(name))
                        || (map != null && (entity.id() == null || !entity.id().map().equals(map))))
                    continue;
                ++count;
                array.put(Describe(entity).put("world", world.name()));
                if (count <= LISTED_IN_MESSAGE)
                    lines.append("\n").append(Line(entity));
            }
        }
        if (count > LISTED_IN_MESSAGE)
            lines.append("\n... ").append(count - LISTED_IN_MESSAGE).append(" more in the data");
        return CommandResult.ok(count + (count == 1 ? " entity" : " entities") + lines,
                new JSONObject().put("entities", array));
    }

    private CommandResult info(CommandContext context) {
        Entity entity = findEntity(context);
        JSONObject data = Describe(entity).put("world", entity.world().name());
        JSONArray components = new JSONArray();
        for (EntityComponent component : entity.components())
            components.put(component.toString());
        data.put("components", components);
        if (entity.carrier() != null)
            data.put("carrier", Label(entity.carrier()));
        JSONArray carried = new JSONArray();
        for (Entity held : entity.carried())
            carried.put(Label(held));
        data.put("carried", carried);
        // A property: the label of its entity, null for none still linked, the labels of its entities for several (a
        // list of objects)
        JSONObject links = new JSONObject();
        List<Entity> targets = new ArrayList<>();
        for (String property : entity.linkNames()) {
            entity.links(property, targets);
            if (targets.isEmpty()) {
                links.put(property, JSONObject.NULL);
            } else if (targets.size() == 1) {
                links.put(property, Label(targets.get(0)));
            } else {
                JSONArray labels = new JSONArray();
                for (Entity target : targets)
                    labels.put(Label(target));
                links.put(property, labels);
            }
        }
        data.put("links", links);
        if (entity.id() != null && entity.world().states().has(entity.id()))
            data.put("state", StateJson(entity.world().states(), entity.id()));
        Scheduler scheduler = EntitiesAccess.entityState().existingScheduler(entity);
        if (scheduler != null)
            data.put("scheduler", ScheduledText.Actions(scheduler));

        StringBuilder message = new StringBuilder(Line(entity));
        message.append("\ncomponents: ").append(components.isEmpty() ? "none" : Join(components));
        if (entity.carrier() != null)
            message.append("\ncarried by ").append(Label(entity.carrier()));
        if (!carried.isEmpty())
            message.append("\ncarries ").append(Join(carried));
        for (String property : links.keySet())
            message.append("\nlink ").append(property).append(" -> ").append(links.get(property));
        if (data.has("state"))
            message.append("\nstate: ").append(data.get("state"));
        if (scheduler != null) {
            JSONArray actions = data.getJSONArray("scheduler");
            message.append("\nscheduler: ").append(ScheduledText.Count(actions.length()));
            ScheduledText.AppendActions(message, actions, "  ");
        }
        return CommandResult.ok(message.toString(), data);
    }

    private CommandResult signal(CommandContext context) {
        Entity entity = findEntity(context);
        String signal = context.get("signal");
        Object value = context.has("value") ? ParseValue(context.get("value")) : null;
        entity.world().signals().send(entity, signal, value, null);
        return CommandResult.ok("Signal " + signal + (value != null ? " = " + value : "") + " queued to "
                        + Label(entity) + ": delivered at the next update of " + entity.world().name(),
                new JSONObject().put("entity", Label(entity)).put("signal", signal)
                        .put("value", value == null ? JSONObject.NULL : value));
    }

    private CommandResult states(CommandContext context) {
        EntityWorld world = single(context);
        String map = context.has("map") ? context.get("map") : null;
        EntityStates states = world.states();
        JSONObject json = states.toJson();
        StringBuilder message = new StringBuilder("States of ").append(world.name());
        if (map == null) {
            for (String name : json.getJSONObject("maps").keySet())
                message.append("\nmap ").append(name).append(": ").append(json.getJSONObject("maps").get(name));
        } else {
            JSONObject maps = json.getJSONObject("maps");
            message.append("\nmap ").append(map).append(": ").append(maps.has(map) ? maps.get(map) : "{}");
        }
        JSONObject tiles = json.getJSONObject("tiles");
        if (map != null)
            tiles.keySet().removeIf(name -> !name.equals(map));
        for (String name : tiles.keySet())
            message.append("\ntiles changed in ").append(name).append(": ").append(states.tiles(name).count());
        JSONObject entities = json.getJSONObject("entities");
        JSONObject kept = new JSONObject();
        Set<EntityId> ids = new LinkedHashSet<>(states.entities().keySet());
        ids.addAll(states.removedForGood());
        for (EntityId entity : ids) {
            String id = entity.toString();
            if (!entities.has(id) || (map != null && !entity.map().equals(map)))
                continue;
            kept.put(id, entities.get(id));
            message.append("\n").append(id).append(": ").append(entities.get(id));
        }
        json.put("entities", kept);
        return CommandResult.ok(message.toString(), json.put("world", world.name()));
    }

    private CommandResult reset(CommandContext context) {
        EntityWorld world = single(context);
        String map = context.get("map");
        world.states().resetMap(map);
        return CommandResult.ok("States of the map " + map + " reset in " + world.name()
                        + ": its entities made again find them new",
                new JSONObject().put("world", world.name()).put("map", map));
    }

    private CommandResult draw(CommandContext context, boolean enabled) {
        List<EntityWorld> targets = targets(context);
        JSONArray names = new JSONArray();
        for (EntityWorld world : targets) {
            world.setDebugDrawEnabled(enabled);
            names.put(world.name());
        }
        return CommandResult.ok((enabled ? "Drawing on: " : "Drawing off: ")
                + (targets.isEmpty() ? "no world" : Join(names)), new JSONObject().put("worlds", names));
    }

    // Description

    // True when the class of the entity or one of its superclasses has this name: simple, with its outer classes
    // (Outer$Inner) or full
    private static boolean IsOfType(Entity entity, String type) {
        for (Class<?> c = entity.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            if (c.getName().equals(type) || c.getSimpleName().equals(type) || SimpleName(c).equals(type))
                return true;
        }
        return false;
    }

    private static String SimpleName(Class<?> type) {
        String name = type.getName();
        return name.substring(name.lastIndexOf('.') + 1);
    }

    private static String Label(Entity entity) {
        return entity.id() != null ? entity.id().toString() : entity.toString();
    }

    private static String Line(Entity entity) {
        return entity + " at " + Box(entity.x(), entity.y(), entity.width(), entity.height()) + ", layer "
                + entity.layer() + (entity.depth() != 0 ? ", depth " + entity.depth() : "")
                + (entity.isActive() ? "" : ", inactive") + ScriptLine(entity);
    }

    // ", script <name>", with the reason when it is disabled; empty without script
    private static String ScriptLine(Entity entity) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        if (script == null)
            return "";
        return ", script " + script.script() + (script.isDisabled() ? " (disabled: " + script.failure() + ")" : "");
    }

    private static String Box(float x, float y, float width, float height) {
        return Number(x) + ", " + Number(y) + " " + Number(width) + " x " + Number(height);
    }

    private static String Number(float value) {
        return value == (int) value ? Integer.toString((int) value) : Float.toString(value);
    }

    private static JSONObject Describe(Entity entity) {
        return new JSONObject().put("type", SimpleName(entity.getClass())).put("name", entity.name())
                .put("id", entity.id() == null ? JSONObject.NULL : entity.id().toString())
                .put("group", entity.group() == null ? JSONObject.NULL : entity.group().name())
                .put("x", entity.x()).put("y", entity.y()).put("width", entity.width()).put("height", entity.height())
                .put("layer", entity.layer()).put("depth", entity.depth()).put("active", entity.isActive())
                .put("alwaysActive", entity.isAlwaysActive()).put("timeScale", entity.timeScale())
                .put("totalTimeScale", entity.totalTimeScale())
                .put("script", ScriptJson(entity));
    }

    // The script of the entity: its name, disabled and why; null without script
    private static Object ScriptJson(Entity entity) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        if (script == null)
            return JSONObject.NULL;
        return new JSONObject().put("name", script.script()).put("disabled", script.isDisabled())
                .put("failure", script.failure() == null ? JSONObject.NULL : script.failure());
    }

    private static JSONObject StateJson(EntityStates states, EntityId id) {
        SavedValues values = states.entities().get(id);
        JSONObject json = new JSONObject()
                .put("values", values == null ? new JSONObject() : SavedJson.ToJson(values));
        if (states.isRemovedForGood(id))
            json.put("removedForGood", true);
        return json;
    }

    private static String Join(JSONArray array) {
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < array.length(); ++i)
            texts.add(String.valueOf(array.get(i)));
        return String.join(", ", texts);
    }

    // true, false, an integer, a decimal, else the text
    static Object ParseValue(String text) {
        if (text.equals("true") || text.equals("false"))
            return Boolean.parseBoolean(text);
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException ignored) {
            // Not an integer
        }
        try {
            float value = Float.parseFloat(text);
            if (Float.isFinite(value))
                return value;
        } catch (NumberFormatException ignored) {
            // Not a number
        }
        return text;
    }
}
