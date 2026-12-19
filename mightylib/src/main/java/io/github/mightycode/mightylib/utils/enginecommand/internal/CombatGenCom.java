package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.combat.EntityCombat;
import io.github.mightycode.mightylib.entities.combat.Hitbox;
import io.github.mightycode.mightylib.entities.combat.Hurtbox;
import io.github.mightycode.mightylib.entities.internal.EntitiesAccess;
import io.github.mightycode.mightylib.entities.internal.EntityWorlds;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandException;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Option;
import org.joml.Vector4f;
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
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The combat of the entity worlds: hitboxes and hurtboxes by world and entity, invincibility and knockback in
// progress; a hit simulated without attacker
public final class CombatGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "combat";
    private static final String WORLD = "world";
    private static final String ENTITY = "entity";
    // Entities named one per line by the message (all in the data)
    private static final int LISTED_IN_MESSAGE = 40;

    private final Supplier<EntityWorlds> worlds;

    public CombatGenCom() {
        this(() -> EntityWorlds.of(Views.engine()));
    }

    // The worlds of the engine, read when the command runs (tests give their own)
    CombatGenCom(Supplier<EntityWorlds> worlds) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.USER,
                "The combat of the entity worlds: hitboxes, hurtboxes, invincibility, knockback, simulated hits");
        this.worlds = Objects.requireNonNull(worlds, "worlds");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.option(worldOption())
                .executes("The boxes of the worlds by entity, the invincibility and the knockback in progress",
                        this::list)
                .then(literal("hit", "A hit without attacker on an entity, delivered at the next update of its world")
                        .level(ECommandLevel.DEV)
                        .option(Option.of("knockback", "The knockback of the hit, as the one of a hitbox: speed "
                                        + "along the direction and lift upward (units per second), time (seconds)")
                                .value("speed", decimal()).value("lift", decimal()).value("time", decimal()))
                        .then(argument(ENTITY, suggest(this::entityNames), "Identifier (map#id) or name of an entity")
                                .executes("A hit of damage 1 without direction", this::hit)
                                .then(argument("damage", decimal(), "The damage of the hit")
                                        .executes("A hit of this damage without direction", this::hit)
                                        .then(argument("dx", decimal(), "The direction of the hit, x")
                                                .then(argument("dy", decimal(), "The direction of the hit, y (down)")
                                                        .executes("A hit of this damage and direction",
                                                                this::hit))))));
    }

    private Option worldOption() {
        return Option.of(WORLD, "The world, every world without it").value("world", oneOf(this::worldNames));
    }

    private List<String> worldNames() {
        List<String> names = new ArrayList<>();
        for (EntityWorld world : worlds.get().worlds())
            names.add(world.name());
        return names;
    }

    // The entities that have a hurtbox, by identifier and name
    private Set<String> entityNames() {
        Set<String> names = new LinkedHashSet<>();
        for (EntityWorld world : worlds.get().worlds()) {
            EntityCombat combat = CombatOf(world);
            if (combat == null)
                continue;
            for (Hurtbox hurtbox : combat.hurtboxes()) {
                Entity entity = hurtbox.entity();
                if (entity.id() != null)
                    names.add(entity.id().toString());
                if (!entity.name().isEmpty())
                    names.add(entity.name());
            }
        }
        return names;
    }

    private List<EntityWorld> targets(CommandContext context) {
        if (!context.has(WORLD))
            return worlds.get().worlds();
        String name = context.get(WORLD);
        EntityWorld world = worlds.get().find(name);
        if (world == null)
            throw new CommandException("No world " + name);
        return List.of(world);
    }

    private CommandResult list(CommandContext context) {
        Vector4f box = new Vector4f();
        JSONArray array = new JSONArray();
        StringBuilder message = new StringBuilder();
        int listed = 0;
        int more = 0;
        for (EntityWorld world : targets(context)) {
            // A world without boxes has no combat: reading it makes none
            EntityCombat combat = CombatOf(world);
            if (combat == null)
                continue;
            CollisionCategories categories = combat.categories();
            int activeHitboxes = 0;
            for (Hitbox hitbox : combat.hitboxes()) {
                if (hitbox.isActive())
                    ++activeHitboxes;
            }
            int invincible = 0;
            for (Hurtbox hurtbox : combat.hurtboxes()) {
                if (hurtbox.isInvincible())
                    ++invincible;
            }
            JSONArray entities = new JSONArray();
            if (message.length() > 0)
                message.append('\n');
            message.append(world.name()).append(": ").append(combat.hitboxes().size()).append(" hitboxes (")
                    .append(activeHitboxes).append(" active), ").append(combat.hurtboxes().size())
                    .append(" hurtboxes (").append(invincible).append(" invincible)");
            for (Entity entity : world.entities()) {
                JSONArray boxes = new JSONArray();
                StringBuilder line = new StringBuilder();
                for (EntityComponent component : entity.components()) {
                    if (component instanceof Hitbox)
                        boxes.put(Describe((Hitbox) component, categories, box, line));
                    else if (component instanceof Hurtbox)
                        boxes.put(Describe((Hurtbox) component, categories, box, line));
                }
                if (boxes.isEmpty())
                    continue;
                entities.put(new JSONObject().put("entity", Label(entity)).put("boxes", boxes));
                if (listed < LISTED_IN_MESSAGE) {
                    message.append("\n  ").append(Label(entity)).append(':').append(line);
                    ++listed;
                } else {
                    ++more;
                }
            }
            array.put(new JSONObject().put("name", world.name()).put("hitboxes", combat.hitboxes().size())
                    .put("activeHitboxes", activeHitboxes).put("hurtboxes", combat.hurtboxes().size())
                    .put("invincible", invincible).put("categories", new JSONArray(categories.names()))
                    .put("entities", entities));
        }
        if (array.isEmpty())
            return CommandResult.ok("No entity world", new JSONObject().put("worlds", array));
        if (more > 0)
            message.append("\n... ").append(more).append(" more in the data");
        return CommandResult.ok(message.toString(), new JSONObject().put("worlds", array));
    }

    private CommandResult hit(CommandContext context) {
        Entity entity = findEntity(context);
        float damage = context.has("damage") ? ((Double) context.get("damage")).floatValue() : 1;
        float dx = context.has("dx") ? ((Double) context.get("dx")).floatValue() : 0;
        float dy = context.has("dy") ? ((Double) context.get("dy")).floatValue() : 0;
        EntityCombat combat = CombatOf(entity.world());
        if (combat == null || combat.hurtboxOf(entity) == null)
            throw new CommandException(Label(entity) + " has no enabled hurtbox");
        if (!Float.isFinite(damage) || !Float.isFinite(dx) || !Float.isFinite(dy))
            throw new CommandException("The damage and the direction are numbers of a float: " + damage + ", " + dx
                    + ", " + dy);
        List<Double> knockback = context.has("knockback") ? context.get("knockback") : null;
        float speed = knockback != null ? knockback.get(0).floatValue() : 0;
        float lift = knockback != null ? knockback.get(1).floatValue() : 0;
        float time = knockback != null ? knockback.get(2).floatValue() : 0;
        if (!Float.isFinite(speed) || !Float.isFinite(lift) || !Float.isFinite(time) || time < 0)
            throw new CommandException("The knockback is made of numbers of a float, its time at least 0: " + speed
                    + ", " + lift + ", " + time);
        combat.simulateHit(entity, damage, dx, dy, speed, lift, time);
        return CommandResult.ok("Hit of " + Number(damage) + (knockback != null ? " with knockback" : "")
                        + " queued on " + Label(entity) + ", delivered at the next update of " + entity.world().name(),
                new JSONObject().put("entity", Label(entity)).put("world", entity.world().name())
                        .put("damage", damage).put("dx", dx).put("dy", dy)
                        .put("knockback", new JSONObject().put("speed", speed).put("lift", lift).put("time", time))
                        .put("queued", combat.simulatedHits()));
    }

    private static EntityCombat CombatOf(EntityWorld world) {
        return EntitiesAccess.worldHits().existingCombat(world);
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

    private static JSONObject Describe(Hitbox hitbox, CollisionCategories categories, Vector4f box,
                                       StringBuilder line) {
        boolean present = hitbox.box(box);
        line.append(" hitbox ").append(hitbox.isActive() ? "active" : "inactive")
                .append(", damage ").append(Number(hitbox.damage()));
        if (!hitbox.attack().isEmpty())
            line.append(" ").append(hitbox.attack());
        if (hitbox.isRepeat())
            line.append(", repeat");
        if (!present)
            line.append(", absent");
        line.append(';');
        JSONObject data = new JSONObject().put("kind", "hitbox").put("active", hitbox.isActive())
                .put("damage", hitbox.damage()).put("attack", hitbox.attack()).put("repeat", hitbox.isRepeat())
                .put("mask", new JSONArray(categories.names(hitbox.mask())))
                .put("knockback", hitbox.knockback()).put("lift", hitbox.lift())
                .put("knockbackTime", hitbox.knockbackTime()).put("touched", hitbox.touchedCount())
                .put("frameBox", hitbox.frameBox() == null ? JSONObject.NULL : hitbox.frameBox())
                .put("box", present ? BoxJson(box) : JSONObject.NULL);
        if (hitbox.hasDirection())
            data.put("direction", new JSONArray().put(hitbox.directionX()).put(hitbox.directionY()));
        return data;
    }

    private static JSONObject Describe(Hurtbox hurtbox, CollisionCategories categories, Vector4f box,
                                       StringBuilder line) {
        boolean present = hurtbox.box(box);
        line.append(" hurtbox ").append(String.join("|", categories.names(hurtbox.categories())));
        if (!hurtbox.isEnabled())
            line.append(", disabled");
        if (hurtbox.isInvincible())
            line.append(", invincible ").append(Number(hurtbox.invincibleRemaining())).append(" s");
        if (hurtbox.knockbackRemaining() > 0)
            line.append(", knockback ").append(Number(hurtbox.knockbackRemaining())).append(" s");
        if (!present)
            line.append(", absent");
        line.append(';');
        return new JSONObject().put("kind", "hurtbox").put("enabled", hurtbox.isEnabled())
                .put("categories", new JSONArray(categories.names(hurtbox.categories())))
                .put("knockbackScale", hurtbox.knockbackScale()).put("invincibleTime", hurtbox.invincibleTime())
                .put("invincibleRemaining", hurtbox.invincibleRemaining())
                .put("knockbackRemaining", hurtbox.knockbackRemaining())
                .put("lastHitDirection", new JSONArray().put(hurtbox.lastHitDirectionX())
                        .put(hurtbox.lastHitDirectionY()))
                .put("frameBox", hurtbox.frameBox() == null ? JSONObject.NULL : hurtbox.frameBox())
                .put("box", present ? BoxJson(box) : JSONObject.NULL);
    }

    private static JSONArray BoxJson(Vector4f box) {
        return new JSONArray().put(box.x).put(box.y).put(box.z).put(box.w);
    }

    private static String Label(Entity entity) {
        return entity.id() != null ? entity.id().toString() : entity.toString();
    }

    private static String Number(float value) {
        return value == (int) value ? Integer.toString((int) value) : Float.toString(value);
    }
}
