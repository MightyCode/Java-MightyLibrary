package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.gui.TextMenu;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.random.RandomStreams;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scheduling.Phases;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_UP;

/**
 * The example of the guide "From the menu to the result": a stone thrown in a wind. A menu, a strength given by the time
 * a key is held, a hint for a player who does nothing, a result that plays the same wind again.
 */
public class StoneThrow extends Scene {
    static final InputAction UP = InputAction.of("stone:up");
    static final InputAction DOWN = InputAction.of("stone:down");
    static final InputAction THROW = InputAction.of("stone:throw");

    static final class StonePlugin implements IPlugin {
        @Override
        public String namespace() {
            return "stone";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.inputs()
                    .action(UP, any(key(GLFW_KEY_UP), button(Gamepad.BUTTON_DPAD_UP)))
                    .action(DOWN, any(key(GLFW_KEY_DOWN), button(Gamepad.BUTTON_DPAD_DOWN)))
                    .action(THROW, any(key(GLFW_KEY_SPACE), button(Gamepad.BUTTON_SOUTH)));
        }
    }

    /** The settings of the game: its actions. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new StonePlugin());
    }

    private static final float FULL_SECONDS = 1.5f;
    private static final float FARTHEST = 60;
    private static final int STRONGEST_WIND = 9;
    private static final float HINT_SECONDS = 5;

    private Text text;
    private TextMenu title;
    private TextMenu result;
    private long seed;
    private int wind;
    private boolean charging;
    private float strength;
    private float distance;

    // @start region=phases
    enum EPhase { TITLE, AIM, RESULT }

    @Override
    public void launch(String[] args) {
        text = new Text();
        text.setReferenceCamera(screenCamera2D());
        text.setFontSize(24).setReference(EDirection.Up).setAlignment(ETextAlignment.Center)
                .setColor(new Color4f(1, 1, 1, 1)).setPosition(new Vector2f(240, 40));

        title = menu();
        title.add("Play", () -> play(otherSeed()));
        title.add("Quit", () -> context().requestClose());

        result = menu();
        result.add("Same wind again", () -> play(seed));
        result.add("New wind", () -> play(otherSeed()));
        result.add("Menu", () -> phases(EPhase.class).go(EPhase.TITLE));

        Phases<EPhase> phases = phases(EPhase.class);
        phases.phase(EPhase.AIM).onEnter(this::startToAim).onUpdate(seconds -> aim());
        phases.phase(EPhase.RESULT).onEnter(() -> result.select(result.entries().get(0)));
        phases.go(EPhase.TITLE);
    }

    private TextMenu menu() {
        return new TextMenu(context()).setPosition(240, 120).setSpacing(40).setFontSize(24)
                .setupActions(UP, DOWN, THROW);
    }

    @Override
    public void update() {
        super.update();
        EPhase phase = phases(EPhase.class).current();
        if (phase == EPhase.TITLE)
            title.update();
        else if (phase == EPhase.RESULT)
            result.update();
        text.setText(words());
    }
    // @end

    // @start region=seed
    private void play(long seed) {
        this.seed = seed;
        RandomStreams random = engine().random();
        random.setSeed(seed);
        wind = random.game().range(-STRONGEST_WIND, STRONGEST_WIND);
        phases(EPhase.class).go(EPhase.AIM);
    }

    private long otherSeed() {
        // Short enough to be shown and told to a friend
        return engine().random().game().range(0, 999_999);
    }
    // @end

    // @start region=strength
    private void startToAim() {
        charging = false;
        strength = 0;
        context().getInputManager().resetIdleTime();
    }

    private void aim() {
        IInputManager inputs = context().getInputManager();
        if (inputs.inputPressed(THROW)) {
            charging = true;
            strength = 0;
        } else if (charging && inputs.inputReleased(THROW)) {
            // The strength of the last tick held: the time held is 0 again
            distance = Math.max(0, strength * FARTHEST + wind);
            phases(EPhase.class).go(EPhase.RESULT);
        }
        if (charging)
            strength = Math.min(1, Math.max(strength, inputs.heldTime(THROW) / FULL_SECONDS));
    }
    // @end

    // @start region=hint
    private String words() {
        switch (phases(EPhase.class).current()) {
            case AIM:
                boolean lost = context().getInputManager().idleTime() >= HINT_SECONDS;
                return lost ? "Hold the key, then let go" : "Wind " + wind + ", strength " + Math.round(strength * 100);
            case RESULT:
                return "Thrown at " + Math.round(distance) + ", wind number " + seed;
            default:
                return "Stone throw";
        }
    }
    // @end

    @Override
    public void display() {
        setVirtualScene();
        clear();
        text.display();
        if (phases(EPhase.class).is(EPhase.TITLE))
            title.display();
        else if (phases(EPhase.class).is(EPhase.RESULT))
            result.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        if (text == null)
            return;
        text.unload();
        title.unload();
        result.unload();
    }

    EPhase phase() {
        return phases(EPhase.class).current();
    }

    int wind() {
        return wind;
    }

    float distance() {
        return distance;
    }

    String shown() {
        return text.text();
    }
}
