package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.AmbientLightZone2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.EShadowEdge2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.IOcclusion2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2fc;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.choice;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.decimal;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The 2D lighting of the current scene of the targeted window: its state, its ambient, its dither, its reception, its
// shadows and the debug view of its occlusion image
public final class LightGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "light";
    static final String NO_LIGHTING = "The current scene has no 2D lighting (Scene.enableLighting2D)";

    // The scene the command reads: the current scene of the targeted window, null while there is none
    private final Supplier<Scene> view;

    public LightGenCom() {
        this(() -> ListGeneralCommand.targetScenes().getCurrentScene());
    }

    // The scene read when the command runs (tests give their own)
    LightGenCom(Supplier<Scene> view) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "2D lighting of the current scene: its light image, ambient, dither, shadows, and lit or not");
        this.view = Objects.requireNonNull(view, "view");
    }

    @Override
    protected void syntax(CommandNode root) {
        String channel = "from 0 to 1, sRGB";
        root.executes("The lighting of the current scene: on, its image, ambient, lights, cost", context -> show())
                .then(literal("ambient", "The light of what no light reaches")
                        .then(argument("red", decimal(0, 1), channel)
                                .then(argument("green", decimal(0, 1), channel)
                                        .then(argument("blue", decimal(0, 1), channel)
                                                .executes(context -> change(lighting -> lighting.setAmbient(
                                                        new Color4f(value(context.get("red")),
                                                                value(context.get("green")),
                                                                value(context.get("blue")), 1f))))))))
                .then(literal("dither", "Ordered dither of the lit draws, against the bands of dark gradients")
                        .then(argument("state", choice("on", "off"), "on or off")
                                .executes(context -> change(lighting -> lighting.setDither(
                                        "on".equals(context.get("state")))))))
                .then(literal("shadows", "The lights with shadows stopped by the occluders, or lit as without")
                        .then(argument("state", choice("on", "off"), "on or off")
                                .executes(context -> change(lighting -> lighting.setShadowsEnabled(
                                        "on".equals(context.get("state")))))))
                .then(literal("edge", "The edge of the shadows of the lights without their own")
                        .then(argument("edge", choice("hard", "smooth"), "hard or smooth")
                                .executes(context -> change(lighting -> lighting.setShadowEdge(
                                        "smooth".equals(context.get("edge")) ? EShadowEdge2D.SMOOTH
                                                : EShadowEdge2D.HARD)))))
                .then(literal("show", "A debug view drawn over the view, not saved")
                        .then(literal("occlusion", "The occlusion image in translucent red over the view, HUD "
                                + "included: switched on or off")
                                .executes(context -> change(lighting -> lighting.setShowOcclusion(
                                        !lighting.isShowOcclusion())))
                                .then(argument("state", choice("on", "off"), "on or off")
                                        .executes(context -> change(lighting -> lighting.setShowOcclusion(
                                                "on".equals(context.get("state"))))))))
                .then(literal("on", "Lit by the lighting (the default)")
                        .executes(context -> change(lighting -> lighting.setEnabled(true))))
                .then(literal("off", "Nothing lit, to compare with the lit picture")
                        .executes(context -> change(lighting -> lighting.setEnabled(false))));
    }

    private static float value(Double value) {
        return value.floatValue();
    }

    private Lighting2D lighting() {
        try {
            Scene scene = view.get();
            return scene == null ? null : scene.lighting2D();
        } catch (RuntimeException e) {
            // No engine or no window: no scene
            return null;
        }
    }

    private CommandResult show() {
        Lighting2D lighting = lighting();
        if (lighting == null)
            return CommandResult.error(NO_LIGHTING);
        return CommandResult.ok(Describe(lighting), data(lighting));
    }

    private CommandResult change(Function<Lighting2D, Lighting2D> change) {
        Lighting2D lighting = lighting();
        if (lighting == null)
            return CommandResult.error(NO_LIGHTING);
        change.apply(lighting);
        return CommandResult.ok(Describe(lighting), data(lighting));
    }

    // One line for the console
    static String Describe(Lighting2D lighting) {
        Color4f ambient = lighting.getAmbient();
        return String.format(Locale.ROOT, "Lighting %s, image %d x %d, ambient %.2f %.2f %.2f, %d lights (%d drawn), "
                        + "dither %s, shadows %s (%s, %s edge, %d lights, %d occluders, %d cells%s), "
                        + "%d ambient zones (%d drawn), image %.3f ms CPU, %s",
                lighting.isEnabled() ? "on" : "off", lighting.imageWidth(), lighting.imageHeight(), ambient.x,
                ambient.y, ambient.z, lighting.lightCount(), lighting.lastDrawnLights(),
                lighting.isDither() ? "on" : "off", lighting.isShadowsEnabled() ? "on" : "off",
                LookName(lighting), EdgeName(lighting), lighting.lastShadowLights(), lighting.lastOccluders(),
                lighting.lastOcclusionCells(),
                lighting.isShowOcclusion() ? ", shown" : "", lighting.ambientZones().size(),
                lighting.lastDrawnAmbientZones(), lighting.lastImageMillis(),
                GpuTime(lighting.lastImageGpuMillis()));
    }

    // The look of the light in the occluders, as the scripts name it
    private static String LookName(Lighting2D lighting) {
        return lighting.getOccluderLight().name().toLowerCase(Locale.ROOT);
    }

    private static String EdgeName(Lighting2D lighting) {
        return lighting.getShadowEdge().name().toLowerCase(Locale.ROOT);
    }

    // The GPU time of the image for the console: known a few frames after the first image (negative before)
    static String GpuTime(double millis) {
        return millis < 0 ? "GPU time not measured yet" : String.format(Locale.ROOT, "%.3f ms GPU", millis);
    }

    private static JSONObject data(Lighting2D lighting) {
        Color4f ambient = lighting.getAmbient();
        return new JSONObject()
                .put("enabled", lighting.isEnabled())
                .put("image", new JSONObject().put("width", lighting.imageWidth()).put("height", lighting.imageHeight())
                        .put("format", Lighting2D.IMAGE_FORMAT.name()).put("cpuMs", lighting.lastImageMillis())
                        .put("placeMs", lighting.lastPlaceMillis()).put("gpuMs", lighting.lastImageGpuMillis()))
                .put("ambient", new JSONArray().put(ambient.x).put(ambient.y).put(ambient.z))
                .put("ambientZones", ambientZones(lighting.ambientZones()))
                .put("drawnAmbientZones", lighting.lastDrawnAmbientZones())
                .put("lights", lighting.lightCount())
                .put("drawnLights", lighting.lastDrawnLights())
                .put("airLights", lighting.lastAirLights())
                .put("airGpuMs", lighting.lastAirGpuMillis())
                .put("dither", lighting.isDither())
                .put("clearLit", lighting.isClearLit())
                .put("shadows", lighting.isShadowsEnabled())
                .put("shadowDepth", lighting.getShadowDepth())
                .put("occluderLight", LookName(lighting))
                .put("shadowEdge", EdgeName(lighting))
                .put("shadowLights", lighting.lastShadowLights())
                .put("occluders", lighting.occluders().size())
                .put("drawnOccluders", lighting.lastOccluders())
                .put("occluderGrids", lighting.occluderGrids().size())
                .put("occlusionCells", lighting.lastOcclusionCells())
                .put("occlusionRects", lighting.lastOcclusionRects())
                .put("occlusion", occlusion(lighting.occlusion()))
                .put("showOcclusion", lighting.isShowOcclusion())
                .put("camera", new JSONArray().put(lighting.getCamera().getCamPosRef().x)
                        .put(lighting.getCamera().getCamPosRef().y));
    }

    // The zones of ambient light, in the order they were added: their center (where it was last drawn for a zone that
    // has an anchor), size and fades in world units
    static JSONArray ambientZones(List<AmbientLightZone2D> zones) {
        JSONArray array = new JSONArray();
        for (AmbientLightZone2D zone : zones) {
            Color4f color = zone.getColor();
            Vector2fc center = zone.getAnchor() == null ? zone.getPosition() : zone.getDrawnPosition();
            array.put(new JSONObject()
                    .put("x", center.x()).put("y", center.y())
                    .put("width", zone.getWidth()).put("height", zone.getHeight())
                    .put("rotation", zone.getRotation())
                    .put("color", new JSONArray().put(color.x).put(color.y).put(color.z))
                    .put("order", zone.getOrder())
                    .put("edgeFade", new JSONArray().put(zone.getEdgeFadeLeft()).put(zone.getEdgeFadeTop())
                            .put(zone.getEdgeFadeRight()).put(zone.getEdgeFadeBottom()))
                    .put("enabled", zone.isEnabled()));
        }
        return array;
    }

    // The rectangle of the occlusion image (pixels of the light image) and the size of its texture
    private static JSONObject occlusion(IOcclusion2D occlusion) {
        JSONObject json = new JSONObject().put("drawn", occlusion.isDrawn()).put("x", occlusion.x())
                .put("y", occlusion.y()).put("width", occlusion.width()).put("height", occlusion.height())
                .put("pixelsPerUnit", occlusion.pixelsPerUnit());
        if (occlusion.texture() != null)
            json.put("texture", new JSONArray().put(occlusion.texture().getWidth())
                    .put(occlusion.texture().getHeight()));
        return json;
    }
}
