package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.SoundComponent;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_E;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_J;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_K;

/**
 * The sounds of the entities, in a room of Tiled (SoundRoom): each entity a rectangle, what they play in a line above.
 * The world camera of the scene does not move: a unit is a pixel of the interface. Nothing moves while the time of the
 * game is paused.
 */
public final class EntitiesZone {
    /** Pulls the lever of the machine. */
    public static final int LEVER = GLFW_KEY_E;
    /** Kills the walker. */
    public static final int KILL = GLFW_KEY_K;
    /** Leaves the room, or enters it again. */
    public static final int LEAVE = GLFW_KEY_J;

    private static final float MARGIN = 40;
    private static final float MAP_TOP = 38;
    // The side of the square of an entity without size (a point)
    private static final float POINT = 10;

    private final Scene scene;
    private final float[] rect;
    private final Map<String, RectangleRenderer> shapes = new LinkedHashMap<>();
    private final Vector2f place = new Vector2f();

    private SoundRoom room;
    private RectangleRenderer ground;
    private Text state;
    private String shownState;

    // rect = {left, top, width, height} in virtual pixels
    public EntitiesZone(Scene scene, float[] rect) {
        this.scene = scene;
        this.rect = rect.clone();
    }

    public void launch() {
        TileMap map = scene.engine().resources().getResource(TileMap.class, SoundRoom.MAP);
        float left = rect[0] + MARGIN;
        float top = rect[1] + MAP_TOP;
        ground = rectangle(new Color4f(0.17f, 0.15f, 0.13f, 1f));
        ground.setPosition(new Vector2f(left, top));
        ground.setSizePix(map.mapWidth() * map.tileWidth(), map.mapHeight() * map.tileHeight());
        shapes.put("river", rectangle(new Color4f(0.15f, 0.3f, 0.55f, 1f)));
        shapes.put("spring", rectangle(new Color4f(0.45f, 0.8f, 0.95f, 1f)));
        shapes.put("machine", rectangle(new Color4f(0.55f, 0.5f, 0.45f, 1f)));
        shapes.put("lever", rectangle(new Color4f(0.85f, 0.45f, 0.25f, 1f)));
        shapes.put("walker", rectangle(new Color4f(0.95f, 0.8f, 0.2f, 1f)));
        shapes.put("visitor", rectangle(new Color4f(1f)));

        state = new Text();
        state.setFontSize(20).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(left, rect[1] + 8)).setColor(new Color4f(1f)).setText(" ");
        state.setReferenceCamera(scene.screenCamera2D());
        shownState = null;
        room = new SoundRoom(map, left, top);
    }

    private RectangleRenderer rectangle(Color4f color) {
        RectangleRenderer rectangle = new RectangleRenderer("colorShape2D");
        rectangle.setColorMode(color);
        rectangle.setReferenceCamera(scene.camera2D());
        return rectangle;
    }

    /** The sounds heard from the visitor of the room, moved by the move keys, or the visitor left alone. */
    public void setVisited(boolean visited) {
        room.setVisited(visited);
    }

    /** The room is not left: its visitor is there. */
    public boolean isIn() {
        return room.isIn();
    }

    public void update() {
        KeyboardManager keyboard = scene.context().getKeyboardManager();
        if (keyboard.keyPressed(LEVER))
            room.pullLever();
        if (keyboard.keyPressed(KILL))
            room.killWalker();
        if (keyboard.keyPressed(LEAVE))
            room.leaveOrEnter();
        room.update();
        show();
    }

    // The text set again only when it changes
    private void show() {
        String line = room.isIn() ? "River, spring    machine: " + (plays("machine") ? "on" : "off") + "    walker: "
                + (plays("walker") ? "alive" : "dead") : "The room is left";
        if (!line.equals(shownState)) {
            shownState = line;
            state.setText(line);
        }
    }

    private boolean plays(String name) {
        Entity entity = room.world().find(name);
        SoundComponent sound = entity == null ? null : entity.component(SoundComponent.class);
        return sound != null && sound.isPlaying();
    }

    public void display() {
        ground.display();
        for (Map.Entry<String, RectangleRenderer> shape : shapes.entrySet()) {
            Entity entity = room.world().find(shape.getKey());
            if (entity != null)
                display(entity, shape.getValue());
        }
        state.display();
    }

    private void display(Entity entity, RectangleRenderer shape) {
        entity.drawPosition(place);
        if (entity.width() > 0) {
            shape.setSizePix(entity.width(), entity.height());
        } else {
            shape.setSizePix(POINT, POINT);
            place.sub(POINT / 2, POINT / 2);
        }
        shape.setPosition(place);
        shape.display();
    }

    public void unload() {
        if (room != null)
            room.close();
        room = null;
        for (RectangleRenderer shape : shapes.values())
            shape.unload();
        shapes.clear();
        if (ground != null)
            ground.unload();
        ground = null;
        if (state != null)
            state.unload();
        state = null;
    }
}
