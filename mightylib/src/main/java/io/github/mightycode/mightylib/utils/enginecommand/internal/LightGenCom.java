package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.choice;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.decimal;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The 2D lighting of the current scene of the targeted window: its state, its ambient, its dither, its reception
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
                "2D lighting of the current scene: its light image, ambient, dither, and lit or not");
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
                        + "dither %s, image %.3f ms CPU, %.3f ms GPU", lighting.isEnabled() ? "on" : "off",
                lighting.imageWidth(), lighting.imageHeight(), ambient.x, ambient.y, ambient.z, lighting.lightCount(),
                lighting.lastDrawnLights(), lighting.isDither() ? "on" : "off", lighting.lastImageMillis(),
                lighting.lastImageGpuMillis());
    }

    private static JSONObject data(Lighting2D lighting) {
        Color4f ambient = lighting.getAmbient();
        return new JSONObject()
                .put("enabled", lighting.isEnabled())
                .put("image", new JSONObject().put("width", lighting.imageWidth()).put("height", lighting.imageHeight())
                        .put("format", Lighting2D.IMAGE_FORMAT.name()).put("cpuMs", lighting.lastImageMillis())
                        .put("gpuMs", lighting.lastImageGpuMillis()))
                .put("ambient", new JSONArray().put(ambient.x).put(ambient.y).put(ambient.z))
                .put("lights", lighting.lightCount())
                .put("drawnLights", lighting.lastDrawnLights())
                .put("airLights", lighting.lastAirLights())
                .put("dither", lighting.isDither())
                .put("clearLit", lighting.isClearLit())
                .put("camera", new JSONArray().put(lighting.getCamera().getCamPosRef().x)
                        .put(lighting.getCamera().getCamPosRef().y));
    }
}
