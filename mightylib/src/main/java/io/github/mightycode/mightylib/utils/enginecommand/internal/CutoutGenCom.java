package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.Cutout2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.choice;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.integer;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The cutout image of the current scene of the targeted window: its state, its zones, its edge and its debug view
public final class CutoutGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "cutout";
    static final String NO_CUTOUT = "The current scene has no cutout image (Scene.enableCutout2D)";

    // The scene the command reads: the current scene of the targeted window, null while there is none
    private final Supplier<Scene> view;

    public CutoutGenCom() {
        this(() -> ListGeneralCommand.targetScenes().getCurrentScene());
    }

    // The scene read when the command runs (tests give their own)
    CutoutGenCom(Supplier<Scene> view) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "Cutout image of the current scene: its zones, its dithered edge, cut or not");
        this.view = Objects.requireNonNull(view, "view");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("The cutout image of the current scene: on, its size, its zones", context -> show())
                .then(literal("show", "The image in translucent cyan over the view, HUD included, not saved: "
                                + "switched on or off")
                        .executes(context -> change(cutout -> cutout.setShowImage(!cutout.isShowImage())))
                        .then(argument("state", choice("on", "off"), "on or off")
                                .executes(context -> change(cutout -> cutout.setShowImage(
                                        "on".equals(context.get("state")))))))
                .then(literal("edge", "Width of the dithered inner border of the zones, drawing only")
                        .then(argument("pixels", integer(0, 64), "pixels of the set, 0 for a sharp border")
                                .executes(context -> change(cutout -> cutout.setEdge(context.get("pixels"))))))
                .then(literal("on", "The zones drawn into the image (the default)")
                        .executes(context -> change(cutout -> cutout.setEnabled(true))))
                .then(literal("off", "The image empty: a hollow wall drawn whole, a bridge not drawn")
                        .executes(context -> change(cutout -> cutout.setEnabled(false))));
    }

    private Cutout2D cutout() {
        try {
            Scene scene = view.get();
            return scene == null ? null : scene.cutout2D();
        } catch (RuntimeException e) {
            // No engine or no window: no scene
            return null;
        }
    }

    private CommandResult show() {
        Cutout2D cutout = cutout();
        if (cutout == null)
            return CommandResult.error(NO_CUTOUT);
        return CommandResult.ok(Describe(cutout), data(cutout));
    }

    private CommandResult change(Function<Cutout2D, Cutout2D> change) {
        Cutout2D cutout = cutout();
        if (cutout == null)
            return CommandResult.error(NO_CUTOUT);
        change.apply(cutout);
        return CommandResult.ok(Describe(cutout), data(cutout));
    }

    // One line for the console
    static String Describe(Cutout2D cutout) {
        CutoutSet2D set = cutout.set();
        return String.format(Locale.ROOT, "Cutout %s, image %d x %d, %s, edge %d px, %d zones drawn in %d rects%s",
                cutout.isEnabled() ? "on" : "off", cutout.getImage().getWidth(), cutout.getImage().getHeight(),
                set == null ? "no set" : set.zones().size() + " zones (" + set.enabledCount() + " on)",
                cutout.edge(), cutout.lastZones(), cutout.lastRects(), cutout.isShowImage() ? ", shown" : "");
    }

    static JSONObject data(Cutout2D cutout) {
        JSONArray zones = new JSONArray();
        CutoutSet2D set = cutout.set();
        int[] bounds = new int[4];
        if (set != null) {
            for (CutoutZone2D zone : set.zones()) {
                zone.bounds(bounds);
                zones.put(new JSONObject()
                        .put("position", new JSONArray().put(zone.x()).put(zone.y()))
                        .put("shape", zone.shape().toString())
                        .put("size", new JSONArray().put(bounds[2]).put(bounds[3]))
                        .put("enabled", zone.isEnabled()));
            }
        }
        return new JSONObject()
                .put("enabled", cutout.isEnabled())
                .put("image", new JSONObject().put("width", cutout.getImage().getWidth())
                        .put("height", cutout.getImage().getHeight()))
                .put("edge", cutout.edge())
                .put("pixelsPerUnit", set == null ? 0 : set.pixelsPerUnit())
                .put("zones", zones)
                .put("drawnZones", cutout.lastZones())
                .put("rects", cutout.lastRects())
                .put("show", cutout.isShowImage());
    }
}
