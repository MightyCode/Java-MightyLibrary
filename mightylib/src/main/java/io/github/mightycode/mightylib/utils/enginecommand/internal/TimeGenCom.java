package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.decimal;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.integer;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The time of the engine: its real and game clocks; pause, tick by tick, scale and freeze of the time of the game
final class TimeGenCom extends BaseCommand {
    static final String COMMAND_NAME = "time";

    // The pause of the console: the game does not lift it with its own, nor the console the one of the game
    static final Identifier PAUSE = Identifier.of(Identifier.ENGINE_NAMESPACE, "console");

    // The time of the engine, read when the command runs (tests give their own)
    private final Supplier<GameTime> time;

    TimeGenCom() {
        this(() -> Views.engine().time());
    }

    TimeGenCom(Supplier<GameTime> time) {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "The time of the engine: real and game clocks; pause, tick by tick, scale and freeze of the game");
        this.time = Objects.requireNonNull(time, "time");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("The real time and the time of the game: scale, pause, freeze, cap of its delta",
                        context -> describe())
                .then(literal("pause", "Pause the time of the game from the next tick (the real time goes on)")
                        .executes(context -> change(game -> game.pause(PAUSE), "Game paused")))
                .then(literal("resume", "Lift the pause of the console from the next tick, not those of the game")
                        .executes(context -> resume(game -> game.resume(PAUSE)))
                        .then(literal("all", "Lift every pause, those of the game included")
                                .executes(context -> resume(Clock::resumeAll))))
                .then(literal("step", "While paused, let the next ticks of the game move by one tick each")
                        .then(argument("ticks", integer(1, 100_000), "Ticks to move, 1 by default")
                                .optional()
                                .executes("Move the paused game by some ticks, then pause again", this::step)))
                .then(literal("scale", "Speed of the game: 1 normal, 0.5 half, 2 double, 0 stopped")
                        .then(argument("scale", decimal(0, 100), "Speed of the game, 0 to 100")
                                .executes("Set the speed of the game from the next tick", this::scale)))
                .then(literal("freeze", "Stop the game for some real seconds (a hit stop)")
                        .then(argument("seconds", decimal(0, 60), "Real seconds of the freeze, 0 to 60")
                                .executes("Freeze the game from the next tick", this::freeze)));
    }

    private CommandResult describe() {
        GameTime engineTime = time.get();
        Clock game = engineTime.game();
        JSONObject data = describe(engineTime);
        StringBuilder message = new StringBuilder()
                .append(String.format(Locale.ROOT, "real %.3f s, game %.3f s, scale %s", engineTime.realTime(),
                        engineTime.currentTime(), Number(game.scale())));
        if (game.isPaused())
            message.append(", paused by ").append(Pauses(game));
        if (game.stepsLeft() > 0)
            message.append(", ").append(game.stepsLeft()).append(" ticks to step");
        if (game.isFrozen())
            message.append(String.format(Locale.ROOT, ", frozen %.3f s", game.freezeLeft()));
        message.append(String.format(Locale.ROOT, ", cap %.3f s", engineTime.maxGameDelta()));
        return CommandResult.ok(message.toString(), data);
    }

    private static JSONObject describe(GameTime engineTime) {
        Clock game = engineTime.game();
        return new JSONObject()
                .put("realTime", engineTime.realTime())
                .put("realDelta", engineTime.realDeltaTime())
                .put("gameTime", engineTime.currentTime())
                .put("gameDelta", engineTime.deltaTime())
                .put("scale", game.scale())
                .put("paused", game.isPaused())
                .put("pauses", new JSONArray(game.pauses().stream().map(Identifier::toString)
                        .collect(Collectors.toList())))
                .put("stepsLeft", game.stepsLeft())
                .put("frozen", game.isFrozen())
                .put("freezeLeft", game.freezeLeft())
                .put("maxDelta", engineTime.maxGameDelta())
                .put("tick", engineTime.fixedDeltaTime());
    }

    private CommandResult change(Consumer<Clock> action, String done) {
        GameTime engineTime = time.get();
        action.accept(engineTime.game());
        return CommandResult.ok(done, describe(engineTime));
    }

    private CommandResult resume(Consumer<Clock> action) {
        GameTime engineTime = time.get();
        Clock game = engineTime.game();
        action.accept(game);
        return CommandResult.ok(game.isPaused()
                ? "Still paused by " + Pauses(game) + " (time resume all lifts every pause)"
                : "Game resumed", describe(engineTime));
    }

    private static String Pauses(Clock game) {
        return game.pauses().stream().map(Identifier::toString).collect(Collectors.joining(", "));
    }

    private CommandResult step(CommandContext context) {
        GameTime engineTime = time.get();
        Clock game = engineTime.game();
        if (!game.isPaused())
            return CommandResult.error("The game is not paused: time pause first");
        int ticks = context.getOr("ticks", 1);
        game.step(ticks);
        return CommandResult.ok(ticks + (ticks == 1 ? " tick" : " ticks") + " to step", describe(engineTime));
    }

    private CommandResult scale(CommandContext context) {
        double scale = context.get("scale");
        GameTime engineTime = time.get();
        engineTime.game().setScale((float) scale);
        return CommandResult.ok("Scale of the game: " + Number((float) scale), describe(engineTime));
    }

    private CommandResult freeze(CommandContext context) {
        double seconds = context.get("seconds");
        GameTime engineTime = time.get();
        engineTime.game().freeze((float) seconds);
        return CommandResult.ok("Game frozen for " + Number((float) seconds) + " s", describe(engineTime));
    }

    // 1 rather than 1.0, 0.5 as it is
    private static String Number(float value) {
        return value == Math.rint(value) ? Integer.toString((int) value) : Float.toString(value);
    }
}
