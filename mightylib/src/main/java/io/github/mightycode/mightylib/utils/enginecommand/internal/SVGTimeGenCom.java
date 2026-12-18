package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGAnimationRegistry;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONObject;

import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.decimal;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

/*
 * The time of every player of SVG animations of the engine (the renderers whose file is animated): svg-time <seconds>
 * pauses them all at that time, those made later too (reference pictures, debug); svg-time resume plays them again
 * from there; svg-time alone tells the state
 */
public final class SVGTimeGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "svg-time";
    private static final String SECONDS = "seconds";

    private final Supplier<SVGAnimationRegistry> registry;

    public SVGTimeGenCom() {
        this(() -> MainAccess.engine().svgGeometries(Views.engine()).animations());
    }

    // The registry given (tests)
    public SVGTimeGenCom(Supplier<SVGAnimationRegistry> registry) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The time of the animations of every SVG file drawn: paused at a time, or playing again");
        this.registry = registry;
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("Whether the animations are held at a time, and how many players there are",
                        context -> state())
                .then(literal("resume", "Play every animation again from where it is")
                        .executes("Play them again", context -> {
                            int players = registry.get().resumeAll();
                            return CommandResult.ok("SVG animations: " + players + " players playing again",
                                    json());
                        }))
                .then(argument(SECONDS, decimal(0, 1e6), "The time of the animations, from the start of each play")
                        .executes("Pause every player at this time (and those made until svg-time resume)",
                                context -> {
                                    double seconds = context.get(SECONDS);
                                    int players = registry.get().holdAll((float) seconds);
                                    return CommandResult.ok("SVG animations: " + players + " players paused at "
                                            + seconds + " s", json());
                                }));
    }

    private CommandResult state() {
        SVGAnimationRegistry animations = registry.get();
        float held = animations.heldTime();
        String message = "SVG animations: " + animations.playerCount() + " players, " + animations.runningCount()
                + " running" + (Float.isNaN(held) ? "" : ", held at " + held + " s");
        return CommandResult.ok(message, json());
    }

    private JSONObject json() {
        SVGAnimationRegistry animations = registry.get();
        float held = animations.heldTime();
        return new JSONObject().put("players", animations.playerCount()).put("running", animations.runningCount())
                .put("held", Float.isNaN(held) ? JSONObject.NULL : held);
    }
}
