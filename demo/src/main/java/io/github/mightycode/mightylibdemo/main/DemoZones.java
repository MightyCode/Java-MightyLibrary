package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.main.utils.IUpdatable;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FreeCamera2DComponent;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FreeCamera3DComponent;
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
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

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
 *     color), every zone keeps working;</li>
 *     <li>a 3D world moved through with the free 3D camera: {@code zones = DemoZones.of3D(this, freeCamera);
 *     zones.place("lights", eye, target);} in units of the world, display() after the world; going to a zone puts the
 *     camera at its eye, looking at its target, at once; the title of the current zone is written at the top of the
 *     screen (no title in the 3D world).</li>
 * </ul>
 * The command zone of the scene (demo:zone) lists the zones or goes to one; Page Down and Page Up
 * (ActionId.ZONE_NEXT, ZONE_PREVIOUS) go to the next and the previous one; isCurrent tells the scene which one, and
 * status adds what a zone shows now to the command. Updated and unloaded with the scene.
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

    // The modes of the zones: their place, and the word of the data of the command
    private enum EMode {
        WORLD("world"), SCREEN("screen"), WORLD_3D("world3d");

        private final String word;

        EMode(String word) {
            this.word = word;
        }
    }

    private final Scene scene;
    private final EMode mode;
    // The camera framed on the zones of a 2D world, null otherwise
    private final Camera2D camera;
    // The camera put at the zones of a 3D world, null otherwise
    private final Camera3D camera3D;
    private final DemoZoneList list;
    // The titles above the zones of a 2D world or of the screen; one title at the top of the screen in a 3D world
    private final List<Text> titles = new ArrayList<>();
    // The four sides of the frame around the highlighted zone on the screen, empty in a world
    private final List<RectangleRenderer> frame = new ArrayList<>();

    // Under each title, null without plates (titlesOnPlates)
    private TextPlate titlePlate;

    // By name of the zones that have one
    private final Map<String, Supplier<String>> statuses = new HashMap<>();

    // The zone gone to last, -1 before the first one
    private int current = -1;
    private boolean checked;

    private DemoZones(Scene scene, EMode mode, Camera2D camera, Camera3D camera3D) {
        this.scene = scene;
        this.mode = mode;
        this.camera = camera;
        this.camera3D = camera3D;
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
        return register(new DemoZones(scene, EMode.WORLD, scene.camera2D(), null));
    }

    /**
     * The zones of this scene in its 3D world (call it in the launch of the scene), as it declares them in DemoScenes:
     * points of view (place(name, eye, target)), the title of the current one at the top of screenCamera2D(); updated
     * and unloaded with it, their command added to it.
     *
     * @param freeCamera the free 3D camera of the scene: the zones put the camera it moves, camera3D()
     */
    public static DemoZones of3D(Scene scene, FreeCamera3DComponent freeCamera) {
        Objects.requireNonNull(freeCamera, "freeCamera");
        DemoZones zones = new DemoZones(scene, EMode.WORLD_3D, null, scene.camera3D());
        Text title = new Text();
        title.setFontSize(TITLE_SIZE).setReference(EDirection.Up).setAlignment(ETextAlignment.Center)
                .setColor(SCREEN_TITLE_COLOR).setText("");
        title.setReferenceCamera(scene.screenCamera2D());
        zones.titles.add(title);
        return register(zones);
    }

    /**
     * The zones of this scene with a fixed interface (call it in the launch of the scene), as it declares them in
     * DemoScenes: places in virtual pixels, on screenCamera2D(), highlighted instead of framed; updated and unloaded
     * with it, their command added to it.
     */
    public static DemoZones screen(Scene scene) {
        DemoZones zones = new DemoZones(scene, EMode.SCREEN, null, null);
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

    /** Draws each title on a white plate that no light changes: for a 2D world with dark zones. */
    public DemoZones titlesOnPlates() {
        if (mode != EMode.WORLD)
            throw new IllegalStateException("Only the titles of the zones of a 2D world are dark");
        if (titlePlate == null)
            titlePlate = new TextPlate(null);
        return this;
    }

    private boolean onScreen() {
        return mode == EMode.SCREEN;
    }

    /**
     * Places a zone the scene declares in DemoScenes: its rectangle (left, top, size), in units of the world (what
     * the camera frames) or in virtual pixels for zones on the screen. Its title is written above its left top
     * corner.
     *
     * @throws IllegalArgumentException for a name the scene does not declare, a zone placed twice, or a zone on the
     * screen that leaves the virtual window with its title and its frame
     * @throws IllegalStateException in a 3D world (place(name, eye, target))
     */
    public DemoZones place(String name, float x, float y, float width, float height) {
        if (mode == EMode.WORLD_3D)
            throw new IllegalStateException("The zones of a 3D world are points of view: place(name, eye, target)");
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

    /**
     * Places a zone the scene declares in DemoScenes, in a 3D world (of3D): the position of the camera and the point
     * it looks at, in units of the world (both copied).
     *
     * @throws IllegalArgumentException for a name the scene does not declare, a zone placed twice, a coordinate not
     * finite or the eye on the target
     * @throws IllegalStateException in a 2D world or on the screen (place(name, x, y, width, height))
     */
    public DemoZones place(String name, Vector3fc eye, Vector3fc target) {
        if (mode != EMode.WORLD_3D)
            throw new IllegalStateException("Only the zones of a 3D world (DemoZones.of3D) are points of view");
        list.place(name, eye, target);
        return this;
    }

    /** Whether the zone is the last one gone to: a scene gives it the keys several zones would read. */
    public boolean isCurrent(String name) {
        return current >= 0 && current == list.indexOf(name);
    }

    /** What the command says of the state of a zone (the text it shows), read each time; null for nothing. */
    public DemoZones status(String name, Supplier<String> status) {
        if (list.indexOf(name) < 0)
            throw new IllegalArgumentException("No zone " + name);
        statuses.put(name, status);
        return this;
    }

    // Goes to a zone, by its rank: the camera framed on it or put at it, or the zone highlighted
    private void goTo(int index) {
        if (mode == EMode.WORLD_3D) {
            current = index;
            DemoZoneList.Zone zone = list.get(index);
            camera3D.setPos(new Vector3f(zone.eye()));
            camera3D.lookAt(new Vector3f(zone.target()));
            Vector2i window = scene.context().getWindow().getInfo().getVirtualSizeRef();
            titles.get(0).setText(zone.title()).setPosition(new Vector2f(window.x * 0.5f, TITLE_GAP));
            return;
        }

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
     * scene, with its world or after its interface; after its 3D world (the title of the current zone).
     */
    public void display() {
        // No title in a 3D world before the first zone gone to
        if (mode == EMode.WORLD_3D && current < 0)
            return;
        for (Text title : titles) {
            if (titlePlate == null)
                title.display();
            else
                titlePlate.display(title);
        }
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
        if (titlePlate != null)
            titlePlate.unload();
        titlePlate = null;
        for (RectangleRenderer side : frame)
            side.unload();
        frame.clear();
    }

    private String mode() {
        return mode.word;
    }

    private JSONObject describe(DemoZoneList.Zone zone) {
        JSONObject described = DemoZoneList.Describe(zone, mode == EMode.WORLD_3D, mode());
        Supplier<String> status = statuses.get(zone.name());
        return status == null ? described : described.put("status", status.get());
    }

    /** demo:zone: the zones of the scene, or the camera framed on one or put at it, or one highlighted. */
    private class ZoneCommand extends BaseCommand {
        ZoneCommand() {
            super(Identifier.of(DemoPlugin.NAMESPACE, "zone"), ECommandLevel.USER,
                    "List the zones of the scene, or go to one (camera framed on it or put at it, or zone highlighted)");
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
                            Supplier<String> status = statuses.get(zone.name());
                            if (status != null)
                                message.append("\n    ").append(status.get().replace("\n", "\n    "));
                        }
                        return CommandResult.ok(message.toString(), new JSONObject().put("zones", zones)
                                .put("current", current < 0 ? JSONObject.NULL : list.get(current).name())
                                .put("mode", mode()));
                    })
                    .then(argument("name", choice(list.names().toArray(new String[0])), "The zone to go to")
                            .executes("Frame the camera on a zone or put it at the zone, or highlight it", context -> {
                                String name = context.get("name");
                                int index = list.indexOf(name);
                                if (!list.missing().isEmpty())
                                    return CommandResult.error("The scene did not place its zones: "
                                            + list.missing());
                                goTo(index);
                                DemoZoneList.Zone zone = list.get(index);
                                String message = onScreen() ? "Zone " + name + " highlighted"
                                        : "Camera " + (mode == EMode.WORLD_3D ? "at" : "on") + " the zone " + name
                                        + ": " + zone.line();
                                return CommandResult.ok(message, describe(zone));
                            }));
        }
    }
}
