package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FollowCamera2DComponent;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.internal.CameraFollowers;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.CommandException;
import io.github.mightycode.mightylib.utils.enginecommand.JsonSelect;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.ArgumentType;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandCondition;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.decimal;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.oneOf;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

/**
 * Inspect and drive the cameras registered in the view of the targeted window, by id or name: its WindowView
 * (WindowView.registerCamera) for a window opened by a context, else the current scene (Scene.registerCamera).
 */
public final class CameraGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "camera";
    public CameraGenCom() {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "Inspect and drive the cameras of the targeted window (id or name, main cameras : main2D, main3D)");
    }

    // The current scene of the targeted window, null while there is none
    private static Scene currentScene() {
        return ListGeneralCommand.targetScenes().getCurrentScene();
    }

    // The view of the targeted window when it is not the main one of its context, null otherwise
    private static WindowView targetView() {
        return Views.engine().targetWindow().getView();
    }

    // The cameras the command sees: those of the view of the targeted window, else of its scene once launched (its
    // cameras only exist from launch() on)
    private static List<Camera> cameras() {
        WindowView view = targetView();
        if (view != null)
            return view.getCameras();

        Scene scene = currentScene();
        if (scene == null || !scene.isLaunched())
            return Collections.emptyList();

        return scene.getCameras();
    }

    // Ids and names of the cameras the command sees
    private static Collection<String> cameraReferences() {
        List<String> references = new ArrayList<>();
        for (Camera camera : cameras()) {
            references.add(camera.getName());
            references.add(String.valueOf(camera.getCameraId()));
        }
        return references;
    }

    @Override
    protected void syntax(CommandNode root) {
        ArgumentType<String> cameras = oneOf(CameraGenCom::cameraReferences);

        root.requires(CommandCondition.window()).requires(CommandCondition.launched(CameraGenCom::currentScene))
                .executes("Cameras of the targeted window (id, name, position...)", context -> list())
                .then(argument("camera", cameras, "Id or name of a camera")
                        .executes("Details of a camera", context -> {
                            Camera camera = find(context.get("camera"));
                            return CommandResult.ok("Camera " + camera.getName(), describe(camera));
                        })
                        .then(literal("move", "Move to a position : x y for a 2D camera, x y z for a 3D camera")
                                .then(argument("x", decimal()).then(argument("y", decimal())
                                        .executes(context -> act(context, "move"))
                                        .then(argument("z", decimal()).executes(context -> act(context, "move"))))))
                        .then(literal("lookat", "3D camera, look at a point")
                                .then(argument("x", decimal()).then(argument("y", decimal())
                                        .then(argument("z", decimal()).executes(context -> act(context, "lookat"))))))
                        .then(literal("zoom", "2D camera, set the zoom (clamped to its limits) : level, or levelX levelY")
                                .then(argument("levelX", decimal())
                                        .executes(context -> act(context, "zoom"))
                                        .then(argument("levelY", decimal()).executes(context -> act(context, "zoom")))))
                        .then(literal("rotation", "2D camera, set the rotation")
                                .then(argument("degrees", decimal()).executes(context -> act(context, "rotation")))));
    }

    private static Camera find(String reference) {
        WindowView view = targetView();
        Scene scene = currentScene();
        Camera camera = null;
        if (view != null)
            camera = view.findCamera(reference);
        else if (scene != null)
            camera = scene.findCamera(reference);
        if (camera == null)
            throw new CommandException("Unknown camera ->" + reference + "<-, write -> camera <- to list them");

        return camera;
    }

    // The numbers given after the action, in the order of the line
    private static CommandResult act(CommandContext context, String action) {
        Camera camera = find(context.get("camera"));

        List<Float> numbers = new ArrayList<>();
        for (String name : new String[]{"x", "y", "z", "levelX", "levelY", "degrees"}) {
            if (context.has(name))
                numbers.add(context.<Double>get(name).floatValue());
        }
        float[] values = new float[numbers.size()];
        for (int i = 0; i < values.length; ++i)
            values[i] = numbers.get(i);

        if (camera instanceof Camera3D)
            return execute3D((Camera3D) camera, action, values);
        if (camera instanceof Camera2D)
            return execute2D((Camera2D) camera, action, values);

        return CommandResult.error("Unsupported camera type " + camera.getClass().getSimpleName());
    }

    private static CommandResult execute3D(Camera3D camera, String action, float[] values) {
        String[] changed;
        switch (action) {
            case "move":
                if (values.length != 3)
                    return CommandResult.error("Usage : camera [camera] move [x] [y] [z]");
                camera.setPos(new Vector3f(values[0], values[1], values[2]));
                changed = new String[]{ "position" };
                break;
            case "lookat":
                if (values.length != 3)
                    return CommandResult.error("Usage : camera [camera] lookat [x] [y] [z]");
                camera.lookAt(new Vector3f(values[0], values[1], values[2]));
                changed = new String[]{ "front", "yaw", "pitch" };
                break;
            default:
                return CommandResult.error("The camera " + camera.getName() + " is 3D : move, lookat");
        }

        // Only the changed fields: -> camera [camera] <- gives everything
        return CommandResult.ok("Camera " + camera.getName() + " updated", JsonSelect.Select(describe(camera), changed));
    }

    private static CommandResult execute2D(Camera2D camera, String action, float[] values) {
        String[] changed;
        switch (action) {
            case "move":
                if (values.length != 2)
                    return CommandResult.error("Usage : camera [camera] move [x] [y]");
                camera.setPos(new Vector2f(values[0], values[1]));
                changed = new String[]{ "position" };
                break;
            case "zoom":
                if (values.length == 1)
                    camera.setZoomLevel(values[0]);
                else if (values.length == 2)
                    camera.setZoomLevel(new Vector2f(values[0], values[1]));
                else
                    return CommandResult.error("Usage : camera [camera] zoom [level] or zoom [levelX] [levelY]");
                // The zoom keeps its reference point: the position changes too
                changed = new String[]{ "zoom", "position" };
                break;
            case "rotation":
                if (values.length != 1)
                    return CommandResult.error("Usage : camera [camera] rotation [degrees]");
                camera.setRotation((float) Math.toRadians(values[0]));
                changed = new String[]{ "rotationDegrees" };
                break;
            default:
                return CommandResult.error("The camera " + camera.getName() + " is 2D : move, zoom, rotation");
        }

        // Only the changed fields: -> camera [camera] <- gives everything
        return CommandResult.ok("Camera " + camera.getName() + " updated", JsonSelect.Select(describe(camera), changed));
    }

    private static CommandResult list() {
        JSONArray cameras = new JSONArray();
        for (Camera camera : cameras())
            cameras.put(describe(camera));

        // The view whose cameras these are: the scene, or the view of a window opened by a context
        WindowView view = targetView();
        JSONObject data = new JSONObject();
        data.put("view", view == null ? "scene" : view.getClass().getSimpleName());
        data.put("cameras", cameras);

        return CommandResult.ok(view == null ? "Cameras of the current scene"
                : "Cameras of the window view " + view.getClass().getSimpleName(), data);
    }

    static JSONObject describe(Camera camera) {
        JSONObject json = new JSONObject();
        json.put("id", camera.getCameraId());
        json.put("name", camera.getName());

        if (camera instanceof Camera3D) {
            Camera3D camera3D = (Camera3D) camera;
            json.put("type", "3D");
            json.put("position", toArray(camera3D.getCamPosRef().x, camera3D.getCamPosRef().y, camera3D.getCamPosRef().z));
            Vector3f front = camera3D.getLookAtVector();
            json.put("front", toArray(front.x, front.y, front.z));
            json.put("yaw", round(camera3D.getYaw()));
            json.put("pitch", round(camera3D.getPitch()));
            json.put("fovDegrees", round(camera3D.getViewAngleDegrees()));
        } else if (camera instanceof Camera2D) {
            Camera2D camera2D = (Camera2D) camera;
            json.put("type", "2D");
            json.put("position", toArray(camera2D.getCamPosRef().x, camera2D.getCamPosRef().y));
            json.put("zoom", toArray(camera2D.getZoomLevel().x, camera2D.getZoomLevel().y));
            json.put("rotationDegrees", round((float) Math.toDegrees(camera2D.getRotation())));
            json.put("ppu", round(camera2D.getPixelsPerUnit()));
            // The setting and the rounding it gives now (AUTO: the scale mode of the window)
            json.put("pixelSnap", camera2D.getPixelSnap().name().toLowerCase(Locale.ROOT));
            json.put("pixelSnapped", camera2D.isPixelSnapped());
            // The rounding step is 1 over them, in units
            json.put("surfacePixelsPerUnit", toArray(camera2D.getSurfacePixelsPerUnitX(),
                    camera2D.getSurfacePixelsPerUnitY()));
            FollowCamera2DComponent follow = CameraFollowers.find(camera2D);
            if (follow != null)
                json.put("follow", describe(follow));
        }

        return json;
    }

    // The component that follows a 2D camera: what it aims, its settings and its state of the last tick, in units
    static JSONObject describe(FollowCamera2DComponent follow) {
        Vector2f vector = new Vector2f();
        JSONObject json = new JSONObject();
        json.put("target", follow.getTarget() != null);
        if (follow.getTarget() != null)
            json.put("aim", toArray(follow.getAim(vector)));
        json.put("goal", toArray(follow.getGoal(vector)));
        json.put("center", toArray(follow.getCenter(vector)));
        json.put("shown", toArray(follow.getShownCenter(vector)));
        json.put("gapPixels", toArray(follow.getPixelGap(vector)));
        json.put("offset", toArray(follow.getOffset(vector)));
        json.put("deadZone", toArray(follow.getDeadZoneWidth(), follow.getDeadZoneHeight()));
        json.put("smoothing", toArray(follow.getSmoothingX(), follow.getSmoothingY()));
        json.put("lookahead", toArray(follow.getLookaheadX(), follow.getLookaheadY()));
        json.put("verticalLock", round(follow.getVerticalLock()));
        if (follow.hasBounds())
            json.put("bounds", toArray(follow.getMinX(), follow.getMinY(), follow.getMaxX(), follow.getMaxY()));
        json.put("bounded", follow.isBounded());
        json.put("shaking", follow.shake().isShaking());
        return json;
    }

    private static JSONArray toArray(Vector2f vector) {
        return toArray(vector.x, vector.y);
    }

    private static JSONArray toArray(float... values) {
        JSONArray array = new JSONArray();
        for (float value : values)
            array.put(round(value));

        return array;
    }

    private static double round(float value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}
