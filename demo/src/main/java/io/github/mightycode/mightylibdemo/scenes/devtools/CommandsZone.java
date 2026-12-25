package io.github.mightycode.mightylibdemo.scenes.devtools;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandCondition;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Option;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.choice;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.decimal;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.integer;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

/**
 * The zone "commands" of DevTools2D: a command of the scene, demo:spawn (level CHEAT), creates shapes in the zone
 * (spawn count --color --size --at x y --shape, spawn clear, spawn list for the developer). It runs under the scene (its
 * view, its OpenGL context) and is added in the init of the scene: during the loading it answers "Scene still
 * loading", its condition being the launch of the scene.
 */
public final class CommandsZone {
    private static final List<String> SHAPES = Arrays.asList("square", "wide", "tall");
    private static final int MAX_SPAWNED = 100;

    private final Scene scene;
    private final DemoZoneArea area;
    private final Random random;
    private final List<Spawned> shapes = new ArrayList<>();
    private Text text;

    /** Built in the init of the scene; rect = {left, top, width, height} in units of the world. */
    public CommandsZone(Scene scene, float[] rect) {
        this.scene = scene;
        random = scene.engine().random().effects();
        this.area = new DemoZoneArea(rect);
    }

    /** The command spawn, to add to the scene in its init. */
    public BaseCommand command() {
        return new SpawnCommand();
    }

    /** Creates the background and the text: launch of the scene. */
    public void launch() {
        area.launch();
        text = area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 18);
        text.setText(describe());
    }

    private String describe() {
        return shapes.size() + " shape(s) created by the command spawn (cheats on first)";
    }

    /** Draws the zone and its shapes, in the world. */
    public void display() {
        area.display();
        for (Spawned shape : shapes)
            shape.renderer.display();
    }

    /** Frees what the launch and the command created. */
    public void unload() {
        for (Spawned shape : shapes)
            shape.renderer.unload();
        shapes.clear();
        area.unload();
    }

    // A shape created by spawn, kept to be listed and removed
    private static final class Spawned {
        private final RectangleRenderer renderer;
        private final String shape;
        private final String color;
        private final Vector2f position;
        private final float width;
        private final float height;

        private Spawned(RectangleRenderer renderer, String shape, String color, Vector2f position, float width,
                        float height) {
            this.renderer = renderer;
            this.shape = shape;
            this.color = color;
            this.position = position;
            this.width = width;
            this.height = height;
        }
    }

    // A shape at a random place of the zone (or at a given one of the world, shifted by its rank)
    private Spawned spawn(String shape, String colorName, float sizeFactor, Vector2f at, int rank) {
        float size = (40 + random.nextInt(40)) * sizeFactor;
        float width = shape.equals("wide") ? size * 2.5f : size;
        float height = shape.equals("tall") ? size * 2.5f : size;

        Color4f color;
        if (colorName == null)
            color = new Color4f(0.3f + random.nextFloat() * 0.7f, 0.3f + random.nextFloat() * 0.7f,
                    0.3f + random.nextFloat() * 0.7f, 1f);
        else if (colorName.equals("red"))
            color = new Color4f(1f, 0.25f, 0.25f, 1f);
        else if (colorName.equals("green"))
            color = new Color4f(0.25f, 1f, 0.25f, 1f);
        else
            color = new Color4f(0.3f, 0.4f, 1f, 1f);

        // Random: the center in the zone, below its text, the shape inside when it fits
        float top = area.y() + DemoZoneArea.MARGIN * 4;
        Vector2f position = at != null ? new Vector2f(at.x + rank * 12f, at.y + rank * 12f)
                : new Vector2f(area.x() + width / 2 + random.nextFloat() * Math.max(0f, area.width() - width),
                        top + height / 2 + random.nextFloat() * Math.max(0f, area.y() + area.height() - top - height));

        RectangleRenderer renderer = new RectangleRenderer("colorShape2D");
        renderer.setColorMode(color);
        renderer.setReferenceDirection(EDirection.None);
        renderer.setSizePix(width, height);
        renderer.setPosition(position);

        return new Spawned(renderer, shape, colorName == null ? "random" : colorName, position, width, height);
    }

    private void clearSpawned() {
        for (Spawned shape : shapes)
            shape.renderer.unload();
        shapes.clear();
        text.setText(describe());
    }

    /**
     * demo:spawn: the example of a command with a declared syntax: a typed argument with bounds, options with values,
     * a branch for the developer only, and a condition (the scene must be launched).
     */
    private final class SpawnCommand extends BaseCommand {
        SpawnCommand() {
            super(Identifier.of(DemoPlugin.NAMESPACE, "spawn"), ECommandLevel.CHEAT, "Create shapes in the scene");
        }

        @Override
        protected void syntax(CommandNode root) {
            // The renderers of the zone only exist from the launch of the scene on
            root.requires(CommandCondition.launched(scene))
                    .then(literal("clear", "Remove the shapes created").executes(context -> {
                        int count = shapes.size();
                        clearSpawned();
                        return CommandResult.ok(count + " shape(s) removed");
                    }))
                    .then(literal("list", "The shapes created with their color, position and size").level(ECommandLevel.DEV)
                            .executes(context -> {
                                JSONArray list = new JSONArray();
                                for (Spawned shape : shapes) {
                                    list.put(new JSONObject().put("shape", shape.shape).put("color", shape.color)
                                            .put("x", shape.position.x).put("y", shape.position.y)
                                            .put("width", shape.width).put("height", shape.height));
                                }
                                return CommandResult.ok(shapes.size() + " shape(s)", new JSONObject().put("shapes", list));
                            }))
                    .then(argument("count", integer(1, MAX_SPAWNED), "Number of shapes to create")
                            .option(Option.of("color", "Color of the shapes (random by default)")
                                    .value("color", choice("red", "green", "blue")))
                            .option(Option.of("size", "Size of the shapes, from half to four times the usual one")
                                    .value("factor", decimal(0.5, 4)).defaultValue(1.0))
                            .option(Option.of("at", "Center of the first shape, in units of the world (random in the"
                                    + " zone by default), each shape shifted from the previous one")
                                    .value("x", decimal()).value("y", decimal()))
                            .option(Option.of("shape", "Proportions of the shapes")
                                    .value("shape", choice(SHAPES.toArray(new String[0]))).defaultValue("square"))
                            .executes("Create shapes in the scene", context -> {
                                int count = context.get("count");
                                float factor = context.<Double>get("size").floatValue();
                                String shape = context.get("shape");
                                String color = context.getOr("color", null);
                                Vector2f at = null;
                                if (context.has("at")) {
                                    List<Double> position = context.get("at");
                                    at = new Vector2f(position.get(0).floatValue(), position.get(1).floatValue());
                                }

                                for (int i = 0; i < count; ++i)
                                    shapes.add(spawn(shape, color, factor, at, i));
                                text.setText(describe());

                                return CommandResult.ok(count + " " + shape + " shape(s) appear",
                                        new JSONObject().put("created", count).put("shapes", shapes.size()));
                            }));
        }
    }
}
