package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.EScreenEffectParameter;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.LutStrip;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectParameter;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectPreset;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectSurface;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Option;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.choice;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.decimal;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.integer;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.path;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The full screen effects of the current scene of the targeted window: their state and cost, an effect turned on or
// off, its intensity, a preset applied again; and the neutral color lookup table as a PNG
public final class ScreenEffectsGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "effects";
    static final String NO_EFFECTS =
            "The current scene has no full screen effects (Scene.enableScreenEffects2D)";
    // In the folder of the player data
    private static final String LUT_FOLDER = "lut";
    private static final String SIZE = "size";

    // The scene the command reads: the current scene of the targeted window, null while there is none
    private final Supplier<Scene> view;

    public ScreenEffectsGenCom() {
        this(() -> ListGeneralCommand.targetScenes().getCurrentScene());
    }

    // The scene read when the command runs (tests give their own)
    ScreenEffectsGenCom(Supplier<Scene> view) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "Full screen effects of the current scene: their values, preset and cost, an effect turned off");
        this.view = Objects.requireNonNull(view, "view");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("The chain of the current scene: its effects in order, their parameters, its preset, its cost",
                        context -> run(chain -> null))
                .then(literal("on", "The effects applied (the default)")
                        .executes(context -> run(chain -> {
                            chain.setEnabled(true);
                            return null;
                        })))
                .then(literal("off", "No effect applied, to compare with the picture")
                        .executes(context -> run(chain -> {
                            chain.setEnabled(false);
                            return null;
                        })))
                .then(literal("effect", "Turns one effect on or off")
                        .then(argument("name", suggest(this::effectNames), "The name of the effect")
                                .then(argument("state", choice("on", "off"), "on or off")
                                        .executes(context -> onEffect(context, effect -> effect.setEnabled(
                                                "on".equals(context.get("state"))))))))
                .then(literal("intensity", "How much of an effect is seen")
                        .then(argument("name", suggest(this::effectNames), "The name of the effect")
                                .then(argument("value", decimal(0, 1), "from 0 to 1")
                                        .executes(context -> onEffect(context, effect -> effect.setIntensity(
                                                context.<Double>get("value").floatValue()))))))
                .then(literal("preset", "Applies again a preset the scene has already applied")
                        .then(argument("name", suggest(this::presetNames), "The name of the preset")
                                .executes(context -> applyPreset(context.get("name"), 0))
                                .then(argument("seconds", decimal(0, 3600), "Duration of the fade")
                                        .executes(context -> applyPreset(context.get("name"),
                                                context.<Double>get("seconds").floatValue())))))
                .then(literal("neutral", "Writes the neutral color lookup table, to grade in an image editor")
                        .option(Option.of(SIZE, "Slices of the table")
                                .value("slices", integer(2, 64)).defaultValue(LutStrip.NEUTRAL_SIZE))
                        .executes("Written in the folder " + LUT_FOLDER + " of the player data",
                                context -> writeNeutral(context, null))
                        .then(argument("path", path(), "Where to write the PNG")
                                .executes(context -> writeNeutral(context, context.get("path")))));
    }

    private ScreenEffects2D effects() {
        try {
            Scene scene = view.get();
            return scene == null ? null : scene.screenEffects2D();
        } catch (RuntimeException e) {
            // No engine or no window: no scene
            return null;
        }
    }

    private List<String> effectNames() {
        List<String> names = new ArrayList<>();
        ScreenEffects2D effects = effects();
        if (effects != null) {
            for (ScreenEffect2D effect : effects.effects())
                names.add(effect.name());
        }
        return names;
    }

    private List<String> presetNames() {
        List<String> names = new ArrayList<>();
        ScreenEffects2D effects = effects();
        if (effects != null) {
            for (ScreenEffectPreset preset : effects.presets())
                names.add(preset.name());
        }
        return names;
    }

    // The change gives a refusal, or null: then the state of the chain
    private CommandResult run(Function<ScreenEffects2D, String> change) {
        ScreenEffects2D effects = effects();
        if (effects == null)
            return CommandResult.error(NO_EFFECTS);
        String refusal = change.apply(effects);
        return refusal != null ? CommandResult.error(refusal) : CommandResult.ok(Describe(effects), data(effects));
    }

    private CommandResult onEffect(CommandContext context, Function<ScreenEffect2D, ScreenEffect2D> change) {
        return run(chain -> {
            ScreenEffect2D effect = chain.effect(context.get("name"));
            if (effect == null)
                return "No effect ->" + context.get("name") + "<- in the chain, it has: " + effectNames();
            change.apply(effect);
            return null;
        });
    }

    private CommandResult applyPreset(String name, float seconds) {
        return run(chain -> {
            for (ScreenEffectPreset preset : chain.presets()) {
                if (preset.name().equals(name)) {
                    chain.transitionTo(preset, seconds);
                    return null;
                }
            }
            return "No preset ->" + name + "<- applied by the scene so far, it applied: " + presetNames();
        });
    }

    private static CommandResult writeNeutral(CommandContext context, Path chosen) {
        int size = context.get(SIZE);
        File file = (chosen != null ? chosen
                : Views.engine().playerData().resolve(LUT_FOLDER + "/neutral" + size + ".png")).toFile();
        try {
            File parent = file.getAbsoluteFile().getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs())
                throw new IOException("can't create the folder " + parent);
            ImageIO.write(LutStrip.Neutral(size), "png", file);
        } catch (IOException e) {
            return CommandResult.error("Neutral table not written to " + file + ": " + e.getMessage());
        }
        return CommandResult.ok("Neutral table of " + size + " slices written to " + file.getAbsolutePath(),
                new JSONObject().put("path", file.getAbsolutePath()).put(SIZE, size));
    }

    // One line for the console, then one per effect
    static String Describe(ScreenEffects2D effects) {
        StringBuilder text = new StringBuilder(String.format(Locale.ROOT,
                "Screen effects %s, %d passes, %d surfaces, %.3f ms CPU, %s, preset %s%s",
                effects.isEnabled() ? "on" : "off", effects.lastPasses(), effects.surfaceCount(),
                effects.lastMillis(), LightGenCom.GpuTime(effects.lastGpuMillis()),
                effects.preset() == null ? "none" : effects.preset().name(),
                effects.isTransitioning() ? " (fading)" : ""));
        for (ScreenEffect2D effect : effects.effects()) {
            text.append("\n  ").append(effect.name()).append(effect.isEnabled() ? "" : " (off)");
            for (ScreenEffectParameter parameter : effect.parameters())
                text.append(", ").append(parameter.name()).append(' ').append(Text(parameter));
            for (ScreenEffectSurface surface : effect.surfaces()) {
                if (surface.isCreated())
                    text.append(", surface ").append(surface.width()).append('x').append(surface.height());
            }
        }
        return text.toString();
    }

    private static String Text(ScreenEffectParameter parameter) {
        if (parameter.kind() == EScreenEffectParameter.LUT)
            return parameter.getFromTexture() == null ? parameter.getTexture() : String.format(Locale.ROOT,
                    "%s to %s (%.2f)", parameter.getFromTexture(), parameter.getTexture(), parameter.getMix());
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < parameter.components(); ++i)
            text.append(i == 0 ? "" : " ").append(String.format(Locale.ROOT, "%.2f", parameter.get(i)));
        return text.toString();
    }

    private static JSONObject data(ScreenEffects2D effects) {
        JSONArray list = new JSONArray();
        for (ScreenEffect2D effect : effects.effects()) {
            JSONObject parameters = new JSONObject();
            for (ScreenEffectParameter parameter : effect.parameters())
                parameters.put(parameter.name(), value(parameter));
            JSONArray surfaces = new JSONArray();
            for (ScreenEffectSurface surface : effect.surfaces()) {
                if (surface.isCreated())
                    surfaces.put(new JSONArray().put(surface.width()).put(surface.height()));
            }
            list.put(new JSONObject().put("name", effect.name()).put("shader", effect.shader())
                    .put("enabled", effect.isEnabled()).put("parameters", parameters)
                    .put("surfaces", surfaces));
        }
        JSONArray presets = new JSONArray();
        for (ScreenEffectPreset preset : effects.presets())
            presets.put(preset.name());
        return new JSONObject().put("enabled", effects.isEnabled()).put("effects", list)
                .put("passes", effects.lastPasses()).put("surfaces", effects.surfaceCount())
                .put("cpuMs", effects.lastMillis()).put("gpuMs", effects.lastGpuMillis())
                .put("preset", effects.preset() == null ? JSONObject.NULL : effects.preset().name())
                .put("presets", presets).put("transitioning", effects.isTransitioning());
    }

    // A number, the numbers of a vector or of a color, or the textures of a table and its fade
    private static Object value(ScreenEffectParameter parameter) {
        if (parameter.kind() == EScreenEffectParameter.NUMBER)
            return parameter.getNumber();
        if (parameter.kind() == EScreenEffectParameter.LUT)
            return new JSONObject().put("texture", parameter.getTexture())
                    .put("from", parameter.getFromTexture() == null ? JSONObject.NULL : parameter.getFromTexture())
                    .put("mix", parameter.getMix());
        JSONArray numbers = new JSONArray();
        for (int i = 0; i < parameter.components(); ++i)
            numbers.put(parameter.get(i));
        return numbers;
    }
}
