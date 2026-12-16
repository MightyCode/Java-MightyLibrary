package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylibdemo.scenes.DemoScenes;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * The zones of a scene of the demo made of several, without GL: the zones the scene declares in DemoScenes, in their
 * order, the place of each one (a rectangle in a 2D world or on the screen for a scene with a fixed interface, or a
 * point of view in a 3D world), the next and the previous one, the camera framed on one and the frame drawn around
 * one. The zones of a list are all rectangles or all points of view. DemoZones draws their titles and gives them a
 * command and two keys.
 */
public final class DemoZoneList {
    /**
     * A zone and its place: a rectangle in a 2D world in units, or on the screen in virtual pixels; or a point of view
     * in a 3D world, the eye of the camera and the point it looks at.
     */
    public static final class Zone {
        private final String name;
        private final String line;
        private float x;
        private float y;
        private float width;
        private float height;
        private final Vector3f eye = new Vector3f();
        private final Vector3f target = new Vector3f();
        private boolean placed;

        private Zone(String name, String line) {
            this.name = name;
            this.line = line;
        }

        /** The word of the command zone. */
        public String name() { return name; }

        /** The line of the zone in DemoScenes. */
        public String line() { return line; }

        /** The title of the zone in the world: its line up to its colon, short enough for zones side by side. */
        public String title() { return TitleOf(line); }

        public float x() { return x; }

        public float y() { return y; }

        public float width() { return width; }

        public float height() { return height; }

        /** The position of the camera at a zone of a 3D world: (0, 0, 0) for a rectangle. */
        public Vector3fc eye() { return eye; }

        /** The point the camera looks at, at a zone of a 3D world: (0, 0, 0) for a rectangle. */
        public Vector3fc target() { return target; }
    }

    // What the zones of a list are placed at: the first zone placed decides, the others follow
    private enum EPlace { NONE, RECTANGLE, POINT_OF_VIEW }

    // The part of the view left free on each side of a framed zone
    static final float MARGIN = 0.08f;

    private final List<Zone> zones = new ArrayList<>();
    private EPlace places = EPlace.NONE;

    // The virtual window the zones of a scene with a fixed interface stay in, with the room of their title above them
    // and their frame; no limit for the zones of a world
    private boolean limited;
    private float windowWidth;
    private float windowHeight;
    private float titleRoom;
    private float frameThickness;

    /** @param declared the zones of the scene (DemoScenes.ZonesOf), in the order of the keys next and previous */
    public DemoZoneList(List<DemoScenes.Zone> declared) {
        for (DemoScenes.Zone zone : declared)
            zones.add(new Zone(zone.name(), zone.line()));
    }

    /**
     * Keeps the zones placed from now on in a virtual window of this size (zones on the screen): each one with the room
     * of its title above it and a frame of this thickness around both (BoundsOf).
     */
    public DemoZoneList limitTo(float windowWidth, float windowHeight, float titleRoom, float frameThickness) {
        this.limited = true;
        this.windowWidth = windowWidth;
        this.windowHeight = windowHeight;
        this.titleRoom = titleRoom;
        this.frameThickness = frameThickness;
        return this;
    }

    /**
     * Places a declared zone: its rectangle (left, top, size) in the world in units, or on the screen in virtual
     * pixels.
     *
     * @throws IllegalArgumentException for a name the scene does not declare, a zone placed twice, a list of points
     * of view, an empty size, or a zone that leaves the window it is limited to (limitTo)
     */
    public Zone place(String name, float x, float y, float width, float height) {
        Zone zone = unplaced(name, EPlace.RECTANGLE);
        if (!(width > 0) || !(height > 0))
            throw new IllegalArgumentException("Zone " + name + " has no size: " + width + " x " + height);
        if (limited) {
            float[] bounds = Bounds(x, y, width, height, titleRoom, frameThickness);
            if (bounds[0] < 0 || bounds[1] < 0 || bounds[0] + bounds[2] > windowWidth
                    || bounds[1] + bounds[3] > windowHeight)
                throw new IllegalArgumentException("Zone " + name + " leaves the window of " + windowWidth + " x "
                        + windowHeight + " with its title and its frame: left " + bounds[0] + ", top " + bounds[1]
                        + ", " + bounds[2] + " x " + bounds[3]);
        }

        zone.x = x;
        zone.y = y;
        zone.width = width;
        zone.height = height;
        zone.placed = true;
        places = EPlace.RECTANGLE;
        return zone;
    }

    /**
     * Places a declared zone of a 3D world: the position of the camera and the point it looks at, in units of the
     * world (both copied).
     *
     * @throws IllegalArgumentException for a name the scene does not declare, a zone placed twice, a list of
     * rectangles, a coordinate not finite, or the eye on the target (no direction to look at)
     */
    public Zone place(String name, Vector3fc eye, Vector3fc target) {
        Zone zone = unplaced(name, EPlace.POINT_OF_VIEW);
        if (!eye.isFinite() || !target.isFinite())
            throw new IllegalArgumentException("Zone " + name + " has a coordinate that is not finite: eye " + eye
                    + ", target " + target);
        if (eye.distanceSquared(target) == 0f)
            throw new IllegalArgumentException("Zone " + name + " looks at its own eye: " + eye);

        zone.eye.set(eye);
        zone.target.set(target);
        zone.placed = true;
        places = EPlace.POINT_OF_VIEW;
        return zone;
    }

    // The declared zone of this name, not placed yet, in a list of zones placed like it
    private Zone unplaced(String name, EPlace place) {
        int index = indexOf(name);
        if (index < 0)
            throw new IllegalArgumentException("Zone " + name + " is not declared in DemoScenes (declared: "
                    + names() + ")");
        Zone zone = zones.get(index);
        if (zone.placed)
            throw new IllegalArgumentException("Zone " + name + " is placed twice");
        if (places != EPlace.NONE && places != place)
            throw new IllegalArgumentException("Zone " + name + " is placed at a "
                    + (place == EPlace.RECTANGLE ? "rectangle" : "point of view") + " among zones placed at "
                    + (places == EPlace.RECTANGLE ? "rectangles" : "points of view"));
        return zone;
    }

    // Whether the zones are points of view in a 3D world; false before the first zone is placed
    boolean pointsOfView() {
        return places == EPlace.POINT_OF_VIEW;
    }

    /**
     * The data of a zone in the command zone: its name, title, line and mode, then its point of view (eye, target:
     * arrays of three numbers) or its rectangle (x, y, width, height).
     */
    public static JSONObject Describe(Zone zone, boolean pointOfView, String mode) {
        JSONObject data = new JSONObject().put("name", zone.name()).put("title", zone.title())
                .put("line", zone.line());
        if (pointOfView)
            data.put("eye", ArrayOf(zone.eye())).put("target", ArrayOf(zone.target()));
        else
            data.put("x", zone.x()).put("y", zone.y()).put("width", zone.width()).put("height", zone.height());
        return data.put("mode", mode);
    }

    private static JSONArray ArrayOf(Vector3fc vector) {
        return new JSONArray().put(vector.x()).put(vector.y()).put(vector.z());
    }

    /** The declared zones the scene never placed: none once its launch is over. */
    public List<String> missing() {
        List<String> missing = new ArrayList<>();
        for (Zone zone : zones) {
            if (!zone.placed)
                missing.add(zone.name);
        }
        return missing;
    }

    public int count() {
        return zones.size();
    }

    public Zone get(int index) {
        return zones.get(index);
    }

    /** The names of the zones, in their order. */
    public List<String> names() {
        List<String> names = new ArrayList<>();
        for (Zone zone : zones)
            names.add(zone.name);
        return names;
    }

    /** The start of a line of zone, before its first colon; the whole line without colon. */
    public static String TitleOf(String line) {
        int colon = line.indexOf(':');
        return colon < 0 ? line : line.substring(0, colon).trim();
    }

    /** The rank of the zone of this name, -1 for a name the scene does not declare. */
    public int indexOf(String name) {
        for (int i = 0; i < zones.size(); ++i) {
            if (zones.get(i).name.equals(name))
                return i;
        }
        return -1;
    }

    /** The zone after this one, the first one after the last or from no zone (-1); -1 without zones. */
    public int next(int current) {
        if (zones.isEmpty())
            return -1;

        return current < 0 ? 0 : (current + 1) % zones.size();
    }

    /** The zone before this one, the last one before the first or from no zone (-1); -1 without zones. */
    public int previous(int current) {
        if (zones.isEmpty())
            return -1;

        return current <= 0 ? zones.size() - 1 : current - 1;
    }

    /**
     * Frames the camera on a placed zone: straight, the zone in the middle of the view, at the largest zoom (the
     * same on both axes) that shows it whole with a margin, within the zoom levels of the camera.
     */
    public static void Frame(Camera2D camera, Zone zone) {
        Frame(camera, zone, 0f);
    }

    /** The same, with this much of the world above the zone framed with it, in units: the room of its title. */
    public static void Frame(Camera2D camera, Zone zone, float above) {
        // The size of the view at zoom 1, in units
        float viewWidth = camera.getViewWidth() * camera.getZoomLevelX();
        float viewHeight = camera.getViewHeight() * camera.getZoomLevelY();
        float room = 1f - 2f * MARGIN;
        float height = zone.height + above;
        float zoom = Math.min(viewWidth * room / zone.width, viewHeight * room / height);

        camera.setRotation(0f);
        camera.setZoomLevel(zoom);
        camera.setViewCenter(zone.x + zone.width * 0.5f, zone.y - above + height * 0.5f);
    }

    /**
     * The rectangle a placed zone takes with this much room of its title above it and a frame of this thickness
     * around both, in its units: {left, top, width, height}.
     */
    public static float[] BoundsOf(Zone zone, float above, float thickness) {
        return Bounds(zone.x, zone.y, zone.width, zone.height, above, thickness);
    }

    private static float[] Bounds(float x, float y, float width, float height, float above, float thickness) {
        return new float[] {
                x - thickness, y - above - thickness, width + 2f * thickness, height + above + 2f * thickness
        };
    }

    /**
     * The four rectangles of the frame around a placed zone and the room of its title above it, each one
     * {left, top, width, height} in the units of the zone: top, bottom, left, right. The frame is outside them, its
     * corners in the top and the bottom sides.
     */
    public static float[][] OutlineOf(Zone zone, float above, float thickness) {
        float[] bounds = BoundsOf(zone, above, thickness);
        float left = bounds[0];
        float top = bounds[1];
        float width = bounds[2];
        float height = bounds[3];
        float side = height - 2f * thickness;
        return new float[][] {
                {left, top, width, thickness},
                {left, top + height - thickness, width, thickness},
                {left, top + thickness, thickness, side},
                {left + width - thickness, top + thickness, thickness, side}
        };
    }
}
