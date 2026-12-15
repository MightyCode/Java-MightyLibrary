package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.main.utils.IUpdatable;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FreeCamera2DComponent;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandCondition;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.scenes.DemoScenes;
import org.joml.Vector2f;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.choice;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;

/**
 * The zones of a scene of the demo made of several: one world moved through with the free camera, one zone per
 * feature, each with its title. The scene declares its zones in DemoScenes (name and line: what the menu and the
 * manual list) and only gives their places here:
 * {@code zones = DemoZones.of(this, DemoCamera.free(this)); zones.place("blend", 660, 60, 580, 240);}
 * then calls display() in its own display, with its world. The command zone of the scene (demo:zone) lists the
 * zones or frames the camera on one; Page Down and Page Up (ActionId.ZONE_NEXT, ZONE_PREVIOUS) go to the next and
 * the previous one. Updated and unloaded with the scene.
 */
public final class DemoZones implements IUpdatable {
    private static final Color4f TITLE_COLOR = new Color4f(0.15f, 0.2f, 0.45f, 1f);
    // The size of the titles in pixels of the window at zoom 1, and their gap above the zone
    private static final float TITLE_SIZE = 20f;
    private static final float TITLE_GAP = 6f;
    // The height kept for a title above its zone: a line of text is higher than its font size
    private static final float TITLE_ROOM = TITLE_SIZE * 1.5f + TITLE_GAP;

    private final Scene scene;
    private final Camera2D camera;
    private final DemoZoneList list;
    private final List<Text> titles = new ArrayList<>();
    private Color4f titleColor = TITLE_COLOR;

    // The zone the camera was framed on last, -1 before the first one
    private int current = -1;
    private boolean checked;

    private DemoZones(Scene scene) {
        this.scene = scene;
        this.camera = scene.camera2D();
        this.list = new DemoZoneList(DemoScenes.ZonesOf(scene.getClass()));
    }

    /**
     * The zones of this scene (call it in the launch of the scene), as it declares them in DemoScenes: updated and
     * unloaded with it, their command added to it.
     *
     * @param freeCamera the free camera of the scene (DemoCamera.free): the zones are framed on the camera it moves
     */
    public static DemoZones of(Scene scene, FreeCamera2DComponent freeCamera) {
        Objects.requireNonNull(freeCamera, "freeCamera");
        DemoZones zones = new DemoZones(scene);
        if (zones.list.count() == 0)
            throw new IllegalStateException(DemoScenes.RelativeName(scene.getClass())
                    + " declares no zone in DemoScenes");
        scene.addUpdatable(zones);
        scene.engine().commands().register(zones.new ZoneCommand(), CommandOwner.Of(scene, "scene"));
        return zones;
    }

    /** The color of the titles placed from now on (a scene with a dark background). */
    public DemoZones setTitleColor(Color4f color) {
        titleColor = color;
        return this;
    }

    /**
     * Places a zone the scene declares in DemoScenes: its rectangle in the world, in units (left, top, size), what
     * the camera frames. Its title is written above its left top corner.
     *
     * @throws IllegalArgumentException for a name the scene does not declare, or a zone placed twice
     */
    public DemoZones place(String name, float x, float y, float width, float height) {
        DemoZoneList.Zone zone = list.place(name, x, y, width, height);

        float size = TITLE_SIZE / camera.getPixelsPerUnit();
        Text title = new Text();
        title.setFontSize(size).setReference(EDirection.LeftDown).setAlignment(ETextAlignment.Left)
                .setColor(titleColor)
                .setPosition(new Vector2f(x, y - TITLE_GAP / camera.getPixelsPerUnit()))
                .setText(zone.title());
        titles.add(title);
        return this;
    }

    /** The zones and their places, without GL. */
    public DemoZoneList list() {
        return list;
    }

    /** The zone the camera was framed on last (command or keys), -1 before the first one. */
    public int current() {
        return current;
    }

    /** Frames the camera on a zone, by its rank. */
    public void goTo(int index) {
        current = index;
        // The title above the zone is framed with it
        DemoZoneList.Frame(camera, list.get(index), TITLE_ROOM / camera.getPixelsPerUnit());
    }

    @Override
    public void update() {
        if (!checked) {
            checked = true;
            List<String> missing = list.missing();
            if (!missing.isEmpty())
                Logger.Error(DemoPlugin.CATEGORY, DemoScenes.RelativeName(scene.getClass()) + " declares zones in "
                        + "DemoScenes that it never placed (DemoZones.place): " + missing);
        }

        if (list.count() == 0 || !list.missing().isEmpty())
            return;

        IInputManager input = scene.context().getInputManager();
        if (input.inputPressed(ActionId.ZONE_NEXT))
            goTo(list.next(current));
        else if (input.inputPressed(ActionId.ZONE_PREVIOUS))
            goTo(list.previous(current));
    }

    @Override
    public void postUpdate() {}

    /** Draws the titles of the zones, in the world: called by the display of the scene. */
    public void display() {
        for (Text title : titles)
            title.display();
    }

    @Override
    public void unload() {
        for (Text title : titles)
            title.unload();
        titles.clear();
    }

    private JSONObject describe(DemoZoneList.Zone zone) {
        return new JSONObject().put("name", zone.name()).put("title", zone.title())
                .put("x", zone.x()).put("y", zone.y()).put("width", zone.width()).put("height", zone.height());
    }

    /** demo:zone: the zones of the scene, or the camera framed on one. */
    private final class ZoneCommand extends BaseCommand {
        ZoneCommand() {
            super(Identifier.of(DemoPlugin.NAMESPACE, "zone"), ECommandLevel.USER,
                    "List the zones of the scene, or frame the camera on one");
        }

        @Override
        protected void syntax(CommandNode root) {
            // The zones are placed by the launch of the scene
            root.requires(CommandCondition.launched(scene))
                    .executes("List the zones of the scene", context -> {
                        JSONArray zones = new JSONArray();
                        StringBuilder message = new StringBuilder(list.count() + " zone(s)");
                        for (int i = 0; i < list.count(); ++i) {
                            DemoZoneList.Zone zone = list.get(i);
                            zones.put(describe(zone));
                            message.append('\n').append(i == current ? "> " : "  ").append(zone.name())
                                    .append(": ").append(zone.title());
                        }
                        return CommandResult.ok(message.toString(), new JSONObject().put("zones", zones)
                                .put("current", current < 0 ? JSONObject.NULL : list.get(current).name()));
                    })
                    .then(argument("name", choice(list.names().toArray(new String[0])), "The zone to frame")
                            .executes("Frame the camera on a zone", context -> {
                                String name = context.get("name");
                                int index = list.indexOf(name);
                                if (!list.missing().isEmpty())
                                    return CommandResult.error("The scene did not place its zones: "
                                            + list.missing());
                                goTo(index);
                                DemoZoneList.Zone zone = list.get(index);
                                return CommandResult.ok("Camera on the zone " + name + ": " + zone.title(),
                                        describe(zone));
                            }));
        }
    }
}
