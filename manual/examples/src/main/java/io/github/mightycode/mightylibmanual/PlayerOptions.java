package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.CheckBox;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.EOrientation;
import io.github.mightycode.mightylib.graphics.gui.Slider;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.graphics.gui.ValueSelector;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.options.ChoiceType;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.RangeType;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * The example of the guide "Options of the player": the options of a game of cards, what they change, and the screen
 * where the player sets them.
 */
public final class PlayerOptions {
    private PlayerOptions() {}

    // @start region=declare
    enum EOpponent { BEGINNER, CLEVER, CHAMPION }

    static final String GAME_PAGE = "Game";

    static final Option<Boolean> HINTS = Option.toggle("cards:hints", true)
            .label("Hints").page(GAME_PAGE);
    // From half to twice the speed, by steps of a tenth
    static final Option<Float> SPEED = Option.range("cards:speed", 1f, 0.5f, 2f, 0.1f)
            .label("Speed of the game").page(GAME_PAGE);
    static final Option<EOpponent> OPPONENT = Option.choice("cards:opponent", EOpponent.CLEVER)
            .label("Opponent").page(GAME_PAGE);
    // @end

    // @start region=register
    static final class CardsPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "cards";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.options()
                    .register(HINTS)
                    .register(OPPONENT)
                    // The effect: called when the game starts, then each time the value changes
                    .register(SPEED, (engine, speed) -> engine.time().game().setScale(speed))
                    // An option of the engine, whose default suits this game better
                    .defaultValue(EngineOptionKeys.MUTED_WITHOUT_FOCUS, true);
        }
    }
    // @end

    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new CardsPlugin());
    }

    // @start region=read
    /** Whether the card to play shines: asked at each turn, or at each frame, nothing to keep. */
    static boolean showsHint(Engine engine, int secondsWaited) {
        return engine.options().get(HINTS) && secondsWaited >= 5;
    }
    // @end

    // @start region=change
    /** The champion was beaten by a player who asked for no help: harder from now on, in the next runs too. */
    static void championBeaten(Engine engine) {
        engine.options().set(OPPONENT, EOpponent.CHAMPION);
    }
    // @end

    // @start region=screen
    /** The page of the options of the game: a widget per option, which shows its value and changes it. */
    static final class OptionsPage extends Screen {
        private static final float LEFT = 340, MIDDLE = 640, WIDTH = 300, HEIGHT = 44, ROW = 60;

        private EngineOptions options;
        private ButtonStyle style;
        private SliderStyle sliderStyle;
        private ColorDrawable checked, unchecked;
        private Button defaults;
        private final List<Text> labels = new ArrayList<>();
        // What puts the value of its option in each widget, and the version of the options they show
        private final List<Runnable> widgets = new ArrayList<>();
        private int version;

        OptionsPage() {
            setHidesBelow(true);
        }

        @Override
        protected void launch() {
            options = engine().options();
            style = ButtonStyle.textOnly().setTextColor(EGUIState.NORMAL, new Color4f(1, 1, 1, 1));
            sliderStyle = new SliderStyle();
            checked = new ColorDrawable(new Color4f(0.4f, 0.8f, 0.4f, 1));
            unchecked = new ColorDrawable(new Color4f(0.2f, 0.2f, 0.2f, 1));

            toggle(HINTS, 200);
            range(SPEED, 200 + ROW);
            choice(OPPONENT, 200 + 2 * ROW);
            range(EngineOptionKeys.MASTER_VOLUME, 200 + 3 * ROW);
            defaults = group().add(new Button(context(), style)).setText("Back to the defaults");
            defaults.setPosition(LEFT, 200 + 5 * ROW).setSize(2 * WIDTH, HEIGHT);
            show();
        }

        private void toggle(Option<Boolean> option, float y) {
            label(option, y);
            CheckBox box = group().add(new CheckBox(context(), style, checked, unchecked));
            box.setPosition(MIDDLE, y).setSize(WIDTH, HEIGHT).onChange(value -> options.set(option, value));
            widgets.add(() -> box.setChecked(options.get(option)));
        }

        private void range(Option<Float> option, float y) {
            label(option, y);
            RangeType type = (RangeType) options.registered(option).type();
            Slider slider = group().add(new Slider(context(), sliderStyle, EOrientation.HORIZONTAL, type.min(),
                    type.max()));
            slider.setPosition(MIDDLE, y).setSize(WIDTH, HEIGHT).setStep(type.step())
                    .onChange(value -> options.set(option, (float) value));
            widgets.add(() -> slider.setValue(options.get(option)));
        }

        private <T> void choice(Option<T> option, float y) {
            label(option, y);
            ChoiceType<T> type = (ChoiceType<T>) options.registered(option).type();
            ValueSelector<T> selector = group().add(new ValueSelector<>(context(), style, style, type.choices(options),
                    type::id));
            selector.setPosition(MIDDLE, y).setSize(WIDTH, HEIGHT).onChange(value -> options.set(option, value));
            widgets.add(() -> selector.select(options.get(option)));
        }

        private void label(Option<?> option, float y) {
            Text label = new Text();
            label.setReferenceCamera(screenCamera2D());
            label.setFontSize(24).setColor(new Color4f(1, 1, 1, 1)).setPosition(new Vector2f(LEFT, y))
                    .setText(options.registered(option).label());
            labels.add(label);
        }

        private void show() {
            version = options.version();
            for (Runnable widget : widgets)
                widget.run();
        }

        @Override
        protected void update() {
            if (group().activated() == defaults)
                options.resetPage(GAME_PAGE);
            // Changed by a widget, the button above or a command: every widget shows its value again
            if (version != options.version())
                show();
        }

        @Override
        protected void display() {
            for (Text label : labels)
                label.display();
        }

        @Override
        protected void unload() {
            for (Text label : labels)
                label.unload();
            style.unload();
            sliderStyle.unload();
            checked.unload();
            unchecked.unload();
        }
    }
    // @end
}
