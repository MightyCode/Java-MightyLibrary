package io.github.mightycode.mightylibdemo.scenes.devtools;

import io.github.mightycode.mightylib.console.IConsoleService;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandCondition;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.json.JSONObject;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.integer;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_F;

/**
 * The zone "console" of DevTools2D: a feed writes lines of every type in the console at a regular pace, to try it
 * while the log moves (the scroll anchor, "console logs off|on", the selection, the indicator of the lines below, the
 * colors). Each tick writes one line of a type in turn: System.out, System.err, console message, a long line cut at
 * the width, a line with tabulations. Stopped at first; F starts or stops it, and the command of the scene demo:feed
 * (level DEV) gives its state, starts it, stops it or sets its interval.
 */
public final class ConsoleFeedZone {
    /** Starts or stops the feed. */
    public static final int FEED = GLFW_KEY_F;
    private static final int MIN_INTERVAL = 100;
    private static final int MAX_INTERVAL = 2000;
    private static final String LONG_LINE = "A long line that has to be cut at the width of the console: the quick brown"
            + " fox jumps over the lazy dog, again and again, and the same goes for the rest of this very long sentence"
            + " that goes on and on until it is surely wider than any panel, even a very wide one.";

    private final Scene scene;
    private final DemoZoneArea area;
    private Text text;
    // What the text shows: written again only when one of them changes
    private boolean shownRunning;
    private int shownInterval = -1;
    private int shownLines = -1;

    private boolean running;
    private int intervalMilliseconds = 500;
    private long lastLine;
    private int lines;

    /** Built in the init of the scene; rect = {left, top, width, height} in units of the world. */
    public ConsoleFeedZone(Scene scene, float[] rect) {
        this.scene = scene;
        this.area = new DemoZoneArea(rect);
    }

    /** The command feed, to add to the scene in its init. */
    public BaseCommand command() {
        return new FeedCommand();
    }

    /** Creates the background and the text: launch of the scene. */
    public void launch() {
        area.launch();
        text = area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 20);
        showState();
    }

    /** F starts or stops the feed; writes a line when its interval has passed. */
    public void update() {
        if (scene.context().getKeyboardManager().keyPressed(FEED))
            setRunning(!running);

        long now = System.nanoTime();
        if (running && now - lastLine >= intervalMilliseconds * 1_000_000L) {
            lastLine = now;
            writeLine();
        }
        showState();
    }

    private void setRunning(boolean running) {
        if (running && !this.running)
            lastLine = System.nanoTime();
        this.running = running;
    }

    // The text changes only when the state does
    private void showState() {
        if (running == shownRunning && intervalMilliseconds == shownInterval && lines == shownLines)
            return;
        shownRunning = running;
        shownInterval = intervalMilliseconds;
        shownLines = lines;
        text.setText((running ? "Feed running" : "Feed stopped") + ": one line every " + intervalMilliseconds
                + " ms\n" + lines + " line(s) written\nOpen the console to watch it");
    }

    // One line of a type, the type changes at each line
    private void writeLine() {
        ++lines;
        switch (lines % 5) {
            case 0:
                System.out.println("-- Feed " + lines + ": program output (System.out)");
                break;
            case 1:
                System.err.println("-- Feed " + lines + ": program error (System.err)");
                break;
            case 2:
                IConsoleService console = scene.engine().console();
                if (console != null)
                    console.print("Feed " + lines + ": message of the game");
                break;
            case 3:
                System.out.println("-- Feed " + lines + ": " + LONG_LINE);
                break;
            default:
                System.out.println("-- Feed " + lines + ":\tline\twith\ttabulations");
                break;
        }
    }

    /** Draws the zone, in the world. */
    public void display() {
        area.display();
    }

    /** Frees what the launch created. */
    public void unload() {
        area.unload();
    }

    /** demo:feed: the state of the feed, on, off, or an interval that starts it. */
    private final class FeedCommand extends BaseCommand {
        FeedCommand() {
            super(Identifier.of(DemoPlugin.NAMESPACE, "feed"), ECommandLevel.DEV,
                    "The feed of the console: state, on, off or its interval");
        }

        private CommandResult state(String message) {
            return CommandResult.ok(message + ": " + (running ? "running" : "stopped") + ", one line every "
                    + intervalMilliseconds + " ms, " + lines + " line(s) written", new JSONObject()
                    .put("running", running).put("interval", intervalMilliseconds).put("lines", lines));
        }

        @Override
        protected void syntax(CommandNode root) {
            // The zone and its text only exist from the launch of the scene on
            root.requires(CommandCondition.launched(scene))
                    .executes("The state of the feed", context -> state("Feed"))
                    .then(literal("on", "Start the feed").executes(context -> {
                        setRunning(true);
                        return state("Feed started");
                    }))
                    .then(literal("off", "Stop the feed").executes(context -> {
                        setRunning(false);
                        return state("Feed stopped");
                    }))
                    .then(argument("interval", integer(MIN_INTERVAL, MAX_INTERVAL),
                            "Milliseconds between two lines; starts the feed")
                            .executes("Set the interval of the feed and start it", context -> {
                                int interval = context.get("interval");
                                intervalMilliseconds = interval;
                                setRunning(true);
                                return state("Feed started");
                            }));
        }
    }
}
