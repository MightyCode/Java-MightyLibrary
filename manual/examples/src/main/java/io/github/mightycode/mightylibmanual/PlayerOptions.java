package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionDraft;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.scenes.screen.IOptionWidget;
import io.github.mightycode.mightylib.scenes.screen.OptionWidgetLook;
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
                    // The effect: called when the game starts, then each time the value changes
                    .register(SPEED, (engine, speed) -> engine.time().game().setScale(speed))
                    .register(OPPONENT)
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
    /** The page of the options of the game, then the volume: a widget per option, made for its type of values. */
    static final class OptionsPage extends Screen {
        private static final float LEFT = 340, MIDDLE = 640, WIDTH = 300, HEIGHT = 44, ROW = 60;

        private EngineOptions options;
        private OptionDraft draft;
        private OptionWidgetLook look;
        private ButtonStyle style;
        private SliderStyle sliderStyle;
        private ColorDrawable checked, unchecked;
        private Button defaults;
        private final List<Row<?>> rows = new ArrayList<>();
        // The versions of the values the widgets show
        private int shownOptions, shownDraft;

        OptionsPage() {
            setHidesBelow(true);
        }

        @Override
        protected void launch() {
            options = engine().options();
            draft = options.draft();
            style = ButtonStyle.textOnly().setTextColor(EGUIState.NORMAL, new Color4f(1, 1, 1, 1));
            sliderStyle = new SliderStyle();
            checked = new ColorDrawable(new Color4f(0.4f, 0.8f, 0.4f, 1));
            unchecked = new ColorDrawable(new Color4f(0.2f, 0.2f, 0.2f, 1));
            look = new OptionWidgetLook(context(), style, sliderStyle, checked, unchecked);

            // Those a mod added to the page too, but one to confirm: this page has no button to apply it
            for (Option<?> option : options.page(GAME_PAGE)) {
                if (!option.isHidden() && !option.needsConfirmation())
                    addRow(option);
            }
            addRow(options.registered(EngineOptionKeys.MASTER_VOLUME));
            defaults = group().add(new Button(context(), style)).setText("Back to the defaults");
            defaults.setPosition(LEFT, 200 + (rows.size() + 1) * ROW).setSize(2 * WIDTH, HEIGHT);
            show();
        }

        private void addRow(Option<?> option) {
            rows.add(new Row<>(option, 200 + rows.size() * ROW));
        }

        private void show() {
            shownOptions = options.version();
            shownDraft = draft.version();
            for (Row<?> row : rows)
                row.show();
        }

        @Override
        protected void update() {
            if (group().activated() == defaults)
                draft.chooseDefaults(options.page(GAME_PAGE));
            // Changed by a widget, the button above or a command: every widget shows its value again
            if (shownOptions != options.version() || shownDraft != draft.version())
                show();
        }

        @Override
        protected void display() {
            for (Row<?> row : rows) {
                row.label.display();
                row.value.display();
            }
        }

        @Override
        protected void unload() {
            for (Row<?> row : rows) {
                row.widget.unload();
                row.label.unload();
                row.value.unload();
            }
            style.unload();
            sliderStyle.unload();
            checked.unload();
            unchecked.unload();
        }

        private final class Row<T> {
            final Option<T> option;
            final IOptionWidget<T> widget;
            final Text label, value;

            Row(Option<T> option, float y) {
                this.option = option;
                widget = look.widget(option, this::choose);
                group().add(widget.element());
                widget.place(MIDDLE, y, WIDTH, HEIGHT);
                label = text(LEFT, y).setText(option.label());
                value = text(MIDDLE + WIDTH + 20, y);
            }

            // Refused, or brought back to the value it had: the widget still shows the other one
            private void choose(T chosen) {
                if (!draft.choose(option, chosen))
                    OptionsPage.this.show();
            }

            void show() {
                T now = draft.get(option);
                widget.show(now, draft);
                widget.element().setEnabled(option.isEnabled(draft) && !widget.isReadOnly());
                value.setText(widget.showsText() ? "" : option.text(now));
            }
        }

        private Text text(float x, float y) {
            Text text = new Text();
            text.setReferenceCamera(screenCamera2D());
            return text.setFontSize(24).setColor(new Color4f(1, 1, 1, 1)).setPosition(new Vector2f(x, y));
        }
    }
    // @end
}
