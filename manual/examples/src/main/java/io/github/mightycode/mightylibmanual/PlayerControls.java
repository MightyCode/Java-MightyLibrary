package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.ActionSet;
import io.github.mightycode.mightylib.inputs.ControlChange;
import io.github.mightycode.mightylib.inputs.ControlType;
import io.github.mightycode.mightylib.inputs.EConflictRule;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputGroup;
import io.github.mightycode.mightylib.inputs.InputPicker;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.InputsSection;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.ControlsBlock;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.*;
import static org.lwjgl.glfw.GLFW.*;

/**
 * The example of the guide "Keys and buttons of the player": the actions of a climber who also drives a jeep, open to
 * the player, and the two ways to change them.
 */
public final class PlayerControls {
    private PlayerControls() {}

    // @start region=declare
    static final InputAction JUMP = InputAction.of("climber:jump");
    static final InputAction ROPE = InputAction.of("climber:rope");
    static final InputAction HORN = InputAction.of("climber:horn");
    static final InputAction MAP = InputAction.of("climber:map");

    static final ActionSet ON_FOOT = ActionSet.of("climber:on_foot");
    static final ActionSet DRIVING = ActionSet.of("climber:driving");
    // @end

    static final class ClimberPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "climber";
        }

        @Override
        public void register(EngineRegistry registry) {
            // @start region=register
            registry.inputs()
                    .action(JUMP, any(key(GLFW_KEY_SPACE), button(Gamepad.BUTTON_SOUTH)))
                    .action(ROPE, any(key(GLFW_KEY_E), button(Gamepad.BUTTON_WEST)))
                    .action(HORN, any(key(GLFW_KEY_E), button(Gamepad.BUTTON_NORTH)))
                    .action(MAP, any(key(GLFW_KEY_TAB), button(Gamepad.BUTTON_BACK)))
                    .remappable(JUMP, "Jump")
                    .remappable(ROPE, "Throw the rope")
                    .remappable(HORN, "Horn")
                    .remappable(MAP, "Map");
            // @end

            // @start region=rules
            registry.inputs()
                    // The horn and the rope may have the same key: never used together
                    .set(ON_FOOT, JUMP, ROPE)
                    .set(DRIVING, HORN)
                    // Whatever the player does, Tab opens the map
                    .impose(MAP, key(GLFW_KEY_TAB))
                    // The rope keeps its key: an action that wants it is refused
                    .onConflict(EConflictRule.REFUSE, ROPE)
                    // Kept for the pictures of the screen
                    .forbid(key(GLFW_KEY_F12));
            // @end

            // @start region=headings
            registry.inputs()
                    .heading("On foot", JUMP, ROPE)
                    .heading("Driving", HORN);
            // @end

            // @start region=look
            registry.inputs().slots(3);
            registry.options().replaceBlock(ControlType.class, (options, look, draft) ->
                    new ControlsBlock(options, look, draft)
                            .setDeviceText("Played with")
                            .setPrompts("Press the key", "Press the button")
                            .setupPicker(picker -> picker.setSeconds(10)));
            // @end
        }
    }

    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new ClimberPlugin());
    }

    // @start region=pause
    static MenuScreen pause(Scene scene) {
        return new MenuScreen().setTitle("Pause")
                .add("Resume")
                .addKeepingOpen("Controls", () -> scene.screens()
                        .open(new OptionsScreen().setFirstPage(InputsSection.CONTROLS_PAGE)));
    }
    // @end

    // @start region=picker
    /** Asks for the input of the jump alone, with the device the player holds. */
    static final class JumpScreen extends Screen {
        private final InputGroup group;
        private InputPicker picker;
        private Text text;

        JumpScreen(InputGroup group) {
            this.group = group;
            setHidesBelow(true);
        }

        @Override
        protected void launch() {
            text = new Text();
            text.setReferenceCamera(screenCamera2D());
            text.setFontSize(30).setColor(new Color4f(1, 1, 1, 1)).setPosition(new Vector2f(100, 100));
            picker = new InputPicker(context().getInputManager(), group).start();
        }

        @Override
        protected void update() {
            IInputManager inputs = context().getInputManager();
            boolean waited = picker.isWaiting();
            picker.update(GameTime.RealDeltaTime());
            if (picker.isWaiting()) {
                text.setText("Press the input of the jump: " + (int) Math.ceil(picker.timeLeft()));
            } else if (waited && picker.entry() != null) {
                ControlChange change = engine().controls().choose(JUMP, group, 0, picker.entry());
                text.setText(change.message(inputs));
            } else if (waited) {
                close();
            }
        }

        @Override
        protected void display() {
            text.display();
        }

        @Override
        protected void unload() {
            text.unload();
        }
    }
    // @end

    // @start region=help
    /** "Space: jump", or "A: jump" once the player holds a gamepad: what they chose, on what they use. */
    static String help(IInputManager inputs) {
        return inputs.text(JUMP) + ": jump";
    }
    // @end
}
