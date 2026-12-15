package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.internal.EntityWorlds;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.Animation;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.AnimationStateMachine;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandException;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.oneOf;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The animations: sets of clips, what an entity plays, drawing of the points and boxes of the frames
public final class AnimGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "anim";
    private static final String WORLD = "world";
    private static final String ENTITY = "entity";

    private final Supplier<Resources> resources;
    private final Supplier<EntityWorlds> worlds;

    public AnimGenCom() {
        this(() -> Views.engine().resources(), () -> EntityWorlds.of(Views.engine()));
    }

    // The resources and worlds given (tests)
    AnimGenCom(Supplier<Resources> resources, Supplier<EntityWorlds> worlds) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The animations: sets of clips, what an entity plays, drawing of the points and boxes of the frames");
        this.resources = Objects.requireNonNull(resources, "resources");
        this.worlds = Objects.requireNonNull(worlds, "worlds");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.then(literal("sets", "The sets of animations and their clips")
                        .executes("Every set, loaded or not, with its clips", context -> sets()))
                .then(literal("entity", "What the animations of an entity play")
                        .then(argument(ENTITY, suggest(this::entityNames), "Identifier (map#id) or name of an entity")
                                .executes("Animation, clip, frame, progress, state, points and boxes",
                                        this::entity)))
                .then(literal("draw", "Drawing of the points (crosses) and boxes of the frames of the entities")
                        .then(literal("on", "Draw them")
                                .then(worldArgument(true)))
                        .then(literal("off", "Draw nothing")
                                .then(worldArgument(false))));
    }

    private CommandNode worldArgument(boolean enabled) {
        return argument(WORLD, oneOf(this::worldNames), "Name of a world, every world without it")
                .optional()
                .executes(enabled ? "Drawing on for every world, or this one" : "Drawing off for every world, or this one",
                        context -> draw(context, enabled));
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
                if (entity.component(AnimationComponent.class) == null)
                    continue;
                if (entity.id() != null)
                    names.add(entity.id().toString());
                if (!entity.name().isEmpty())
                    names.add(entity.name());
            }
        }
        return names;
    }

    private CommandResult sets() {
        Resources res = resources.get();
        JSONArray array = new JSONArray();
        StringBuilder message = new StringBuilder();
        List<String> names = new ArrayList<>(res.getResourceNames(AnimationSetData.class));
        names.sort(null);
        message.append(names.size()).append(names.size() == 1 ? " set" : " sets");
        for (String name : names) {
            AnimationSetData set = res.getResource(AnimationSetData.class, name);
            JSONObject json = new JSONObject().put("name", name).put("loaded", set.isLoaded());
            message.append("\n").append(name);
            if (set.isLoaded()) {
                JSONArray clips = new JSONArray();
                List<String> clipTexts = new ArrayList<>();
                for (int i = 0; i < set.clipCount(); ++i) {
                    AnimationClip clip = set.clip(i);
                    clips.put(ClipJson(clip));
                    clipTexts.add(clip.name() + " (" + clip.frameCount() + ")");
                }
                json.put("texture", set.textureName()).put("clips", clips);
                message.append(": ").append(String.join(", ", clipTexts));
            } else {
                message.append(": not loaded");
            }
            array.put(json);
        }
        return CommandResult.ok(message.toString(), new JSONObject().put("sets", array));
    }

    private CommandResult entity(CommandContext context) {
        Entity entity = findEntity(context.get(ENTITY));
        JSONArray components = new JSONArray();
        StringBuilder message = new StringBuilder(entity.toString());
        List<EntityComponent> all = entity.components();
        for (int c = 0; c < all.size(); ++c) {
            if (!(all.get(c) instanceof AnimationComponent))
                continue;
            AnimationComponent component = (AnimationComponent) all.get(c);
            Animation animation = component.animator().getCurrentAnimation();
            AnimationClip clip = animation.clipPlayed();
            JSONObject json = new JSONObject()
                    .put("animation", component.animator().getCurrentName())
                    .put("set", animation.set().getDataName())
                    .put("clip", clip.name())
                    .put("frame", animation.getCurrentFrame())
                    .put("frames", clip.frameCount())
                    .put("turn", animation.getTurn())
                    .put("progress", animation.progress())
                    .put("finished", animation.isAnimationFinished())
                    .put("timeScale", animation.getTimeScale())
                    .put("speed", component.animator().getCurrentAnimationSpeed())
                    .put("flipH", component.isFlipX())
                    // No vertical flip without renderer
                    .put("flipV", component.renderer() != null && component.renderer().isVerticalFlip());
            message.append("\n").append(component.animator().getCurrentName()).append(": clip ").append(clip.name())
                    .append(", frame ").append(animation.getCurrentFrame() + 1).append("/").append(clip.frameCount())
                    .append(", progress ").append(Math.round(animation.progress() * 100)).append(" %")
                    .append(animation.isAnimationFinished() ? ", finished" : "");
            AnimationStateMachine machine = component.stateMachine();
            if (machine != null && machine.current() != null) {
                json.put("state", machine.current());
                message.append(", state ").append(machine.current());
            }
            JSONObject points = new JSONObject();
            Vector2f point = new Vector2f();
            for (int i = 0; i < clip.pointCount(); ++i) {
                if (component.point(i, point))
                    points.put(clip.pointName(i), new JSONArray().put(point.x).put(point.y));
            }
            JSONObject boxes = new JSONObject();
            Vector4f box = new Vector4f();
            for (int i = 0; i < clip.boxCount(); ++i) {
                if (component.box(i, box))
                    boxes.put(clip.boxName(i), new JSONArray().put(box.x).put(box.y).put(box.z).put(box.w));
            }
            json.put("points", points).put("boxes", boxes);
            if (!points.isEmpty())
                message.append(", points ").append(String.join(", ", points.keySet()));
            if (!boxes.isEmpty())
                message.append(", boxes ").append(String.join(", ", boxes.keySet()));
            components.put(json);
        }
        if (components.isEmpty())
            throw new CommandException(entity + " has no animation");
        return CommandResult.ok(message.toString(), new JSONObject().put("entity", entity.toString())
                .put("animations", components));
    }

    // The entity named by its identifier or its name, in the first world that has it
    private Entity findEntity(String text) {
        EntityId id = null;
        try {
            id = EntityId.parse(text);
        } catch (IllegalArgumentException ignored) {
            // A name
        }
        for (EntityWorld world : worlds.get().worlds()) {
            Entity entity = id != null ? world.find(id) : null;
            if (entity == null)
                entity = world.find(text);
            if (entity != null)
                return entity;
        }
        throw new CommandException("No entity " + text);
    }

    private CommandResult draw(CommandContext context, boolean enabled) {
        List<EntityWorld> targets;
        if (context.has(WORLD)) {
            EntityWorld world = worlds.get().find(context.get(WORLD));
            if (world == null)
                throw new CommandException("No world " + context.get(WORLD));
            targets = List.of(world);
        } else {
            targets = worlds.get().worlds();
        }
        JSONArray names = new JSONArray();
        List<String> texts = new ArrayList<>();
        for (EntityWorld world : targets) {
            world.setAnimationDebugDrawEnabled(enabled);
            names.put(world.name());
            texts.add(world.name());
        }
        return CommandResult.ok((enabled ? "Animation drawing on: " : "Animation drawing off: ")
                + (targets.isEmpty() ? "no world" : String.join(", ", texts)), new JSONObject().put("worlds", names));
    }

    private static JSONObject ClipJson(AnimationClip clip) {
        JSONArray points = new JSONArray();
        for (int i = 0; i < clip.pointCount(); ++i)
            points.put(clip.pointName(i));
        JSONArray boxes = new JSONArray();
        for (int i = 0; i < clip.boxCount(); ++i)
            boxes.put(clip.boxName(i));
        return new JSONObject().put("name", clip.name()).put("frames", clip.frameCount())
                .put("direction", clip.direction().jsonName()).put("repeat", clip.repeat())
                .put("duration", clip.duration()).put("points", points).put("boxes", boxes);
    }
}
