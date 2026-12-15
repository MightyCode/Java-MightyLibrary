package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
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
import org.joml.Vector2i;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.choice;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;

/**
 * The zones of a scene of the demo made of several, one per feature, each with its title (the start of its line,
 * before the colon). The scene declares its zones in DemoScenes (name and line: what the menu and the manual list)
 * and only gives their places here, then calls display() in its own display. Two modes:
 * <ul>
 *     <li>a world moved through with the free camera: {@code zones = DemoZones.of(this, DemoCamera.free(this));
 *     zones.place("blend", 660, 60, 580, 240);} in units of the world, display() with the world; going to a zone
 *     frames the camera on it;</li>
 *     <li>a fixed interface, for a scene without free camera (its interface on screenCamera2D(), or inputs a free
 *     camera would take): {@code zones = DemoZones.screen(this); zones.place("axes", 660, 80, 580, 300);} in virtual
 *     pixels, display() after the interface; going to a zone highlights it (a frame around it, its title in the same
 *     color), every zone keeps working.</li>
 * </ul>
 * The command zone of the scene (demo:zone) lists the zones or goes to one; Page Down and Page Up
 * (ActionId.ZONE_NEXT, ZONE_PREVIOUS) go to the next and the previous one. Updated and unloaded with the scene.
 */
public final class DemoZones implements IUpdatable {
    // On the light background of a world, on the dark one of a fixed interface
    private static final Color4f TITLE_COLOR = new Color4f(0.15f, 0.2f, 0.45f, 1f);
    private static final Color4f SCREEN_TITLE_COLOR = new Color4f(0.65f, 0.72f, 0.88f, 1f);
    private static final Color4f HIGHLIGHT_COLOR = new Color4f(1f, 0.78f, 0.2f, 1f);
    // The size of the titles in pixels of the window at zoom 1, and their gap above the zone
    private static final float TITLE_SIZE = 20f;
    private static final float TITLE_GAP = 6f;
    // The height kept for a title above its zone: a line of text is higher than its font size
    private static final float TITLE_ROOM = TITLE_SIZE * 1.5f + TITLE_GAP;
    // The thickness of the frame around the highlighted zone, in virtual pixels
    private static final float FRAME_THICKNESS = 2f;

    private final Scene scene;
    // The camera framed on the zones of a world, null for zones on the screen
    private final Camera2D camera;
    private final DemoZoneList list;
    private final List<Text> titles = new ArrayList<>();
    // The four sides of the frame around the highlighted zone on the screen, empty in a world
    private final List<RectangleRenderer> frame = new ArrayList<>();

    // The zone gone to last, -1 before the first one
    private int current = -1;
    private boolean checked;

    private DemoZones(Scene scene, Camera2D camera) {
        this.scene = scene;
        this.camera = camera;
        this.list = new DemoZoneList(DemoScenes.ZonesOf(scene.getClass()));
        if (list.count() == 0)
            throw new IllegalStateException(DemoScenes.RelativeName(scene.getClass())
                    + " declares no zone in DemoScenes");
    }

    /**
     * The zones of this scene in its world (call it in the launch of the scene), as it declares them in DemoScenes:
     * updated and unloaded with it, their command added to it.
     *
     * @param freeCamera the free camera of the scene (DemoCamera.free): the zones are framed on the camera it moves
     */
    public static DemoZones of(Scene scene, FreeCamera2DComponent freeCamera) {
        Objects.requireNonNull(freeCamera, "freeCamera");
        return register(new DemoZones(scene, scene.camera2D()));
    }

    /**
     * The zones of this scene with a fixed interface (call it in the launch of the scene), as it declares them in
     * DemoScenes: places in virtual pixels, on screenCamera2D(), highlighted instead of framed; updated and unloaded
     * with it, their command added to it.
     */
    public static DemoZones screen(Scene scene) {
        DemoZones zones = new DemoZones(scene, null);
        Vector2i window = scene.context().getWindow().getInfo().getVirtualSizeRef();
        zones.list.limitTo(window.x, window.y, TITLE_ROOM, FRAME_THICKNESS);
        for (int i = 0; i < 4; ++i) {
            RectangleRenderer side = new RectangleRenderer("colorShape2D");
            side.setColorMode(HIGHLIGHT_COLOR);
            side.setReferenceCamera(scene.screenCamera2D());
            zones.frame.add(side);
        }
        return register(zones);
    }

    private static DemoZones register(DemoZones zones) {
        zones.scene.addUpdatable(zones);
        zones.scene.engine().commands().register(zones.new ZoneCommand(), CommandOwner.Of(zones.scene, "scene"));
        return zones;
    }

    private boolean onScreen() {
        return camera == null;
    }

    /**
     * Places a zone the scene declares in DemoScenes: its rectangle (left, top, size), in units of the world (what
     * the camera frames) or in virtual pixels for zones on the screen. Its title is written above its left top
     * corner.
     *
     * @throws IllegalArgumentException for a name the scene does not declare, a zone placed twice, or a zone on the
     * screen that leaves the virtual window with its title and its frame
     */
    public DemoZones place(String name, float x, float y, float width, float height) {
        DemoZoneList.Zone zone = list.place(name, x, y, width, height);

        // On the screen, one virtual pixel per unit
        float pixelsPerUnit = onScreen() ? 1f : camera.getPixelsPerUnit();
        Text title = new Text();
        title.setFontSize(TITLE_SIZE / pixelsPerUnit).setReference(EDirection.LeftDown)
                .setAlignment(ETextAlignment.Left).setColor(onScreen() ? SCREEN_TITLE_COLOR : TITLE_COLOR)
                .setPosition(new Vector2f(x, y - TITLE_GAP / pixelsPerUnit))
                .setText(zone.title());
        if (onScreen())
            title.setReferenceCamera(scene.screenCamera2D());
        titles.add(title);
        return this;
    }

    // Goes to a zone, by its rank: the camera framed on it, or the zone highlighted
    private void goTo(int index) {
        if (!onScreen()) {
            current = index;
            // The title above the zone is framed with it
            DemoZoneList.Frame(camera, list.get(index), TITLE_ROOM / camera.getPixelsPerUnit());
            return;
        }

        if (current >= 0)
            titles.get(current).setColor(SCREEN_TITLE_COLOR);
        current = index;
        titles.get(current).setColor(HIGHLIGHT_COLOR);
        float[][] sides = DemoZoneList.OutlineOf(list.get(current), TITLE_ROOM, FRAME_THICKNESS);
        for (int i = 0; i < sides.length; ++i) {
            frame.get(i).setPosition(new Vector2f(sides[i][0], sides[i][1]));
            frame.get(i).setSizePix(sides[i][2], sides[i][3]);
        }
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

    /**
     * Draws the titles of the zones, and the frame of the highlighted one on the screen: called by the display of the
     * scene, with its world or after its interface.
     */
    public void display() {
        for (Text title : titles)
            title.display();
        if (current >= 0) {
            for (RectangleRenderer side : frame)
                side.display();
        }
    }

    @Override
    public void unload() {
        for (Text title : titles)
            title.unload();
        titles.clear();
        for (RectangleRenderer side : frame)
            side.unload();
        frame.clear();
    }

    private String mode() {
        return onScreen() ? "screen" : "world";
    }

    private JSONObject describe(DemoZoneList.Zone zone) {
        return new JSONObject().put("name", zone.name()).put("title", zone.title()).put("line", zone.line())
                .put("x", zone.x()).put("y", zone.y()).put("width", zone.width()).put("height", zone.height())
                .put("mode", mode());
    }

    /** demo:zone: the zones of the scene, or the camera framed on one, or one highlighted. */
    private class ZoneCommand extends BaseCommand {
        ZoneCommand() {
            super(Identifier.of(DemoPlugin.NAMESPACE, "zone"), ECommandLevel.USER,
                    "List the zones of the scene, or go to one (camera framed on it, or zone highlighted)");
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
                                    .append(": ").append(zone.line());
                        }
                        return CommandResult.ok(message.toString(), new JSONObject().put("zones", zones)
                                .put("current", current < 0 ? JSONObject.NULL : list.get(current).name())
                                .put("mode", mode()));
                    })
                    .then(argument("name", choice(list.names().toArray(new String[0])), "The zone to go to")
                            .executes("Frame the camera on a zone, or highlight it", context -> {
                                String name = context.get("name");
                                int index = list.indexOf(name);
                                if (!list.missing().isEmpty())
                                    return CommandResult.error("The scene did not place its zones: "
                                            + list.missing());
                                goTo(index);
                                DemoZoneList.Zone zone = list.get(index);
                                String message = onScreen() ? "Zone " + name + " highlighted"
                                        : "Camera on the zone " + name + ": " + zone.line();
                                return CommandResult.ok(message, describe(zone));
                            }));
        }
    }
}
