package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.EOrientation;
import io.github.mightycode.mightylib.graphics.gui.Slider;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.graphics.gui.ValueSelector;
import io.github.mightycode.mightylib.main.EWindowMode;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.options.ChoiceType;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.RangeType;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.scenes.screen.ConfirmOptionsScreen;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * The example of the guide "Options of the player", for its display: an option that is undone unless the player confirms
 * it, a page with it and the mode of the window, the screen that asks.
 */
public final class DisplayOptions {
    private DisplayOptions() {}

    // @start region=declare
    // Too large, the interface may hide the very slider that made it so
    static final Option<Float> INTERFACE_SIZE = Option.range("cards:interface.size", 1f, 0.5f, 3f, 0.25f)
            .label("Size of the interface").page(EngineOptionKeys.DISPLAY_PAGE).toConfirm();
    // @end

    static final class DisplayPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "cards";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.options().register(INTERFACE_SIZE);
        }
    }

    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new DisplayPlugin());
    }

    // @start region=remove
    /** The game of an arcade cabinet: its display is the one of the project, whoever plays. */
    static EngineConfig cabinet() {
        return config().setPlayerDisplay(false);
    }
    // @end

    /** The page of the display: the mode of the window, the size of the interface. */
    static final class DisplayPage extends Screen {
        private static final float LEFT = 490, WIDTH = 300, HEIGHT = 44;

        private EngineOptions options;
        private ButtonStyle style;
        private SliderStyle sliderStyle;
        private ValueSelector<EWindowMode> mode;
        private Slider size;
        private int version;

        @Override
        protected void launch() {
            options = engine().options();
            style = ButtonStyle.textOnly().setTextColor(EGUIState.NORMAL, new Color4f(1, 1, 1, 1));
            sliderStyle = new SliderStyle();

            ChoiceType<EWindowMode> modes =
                    (ChoiceType<EWindowMode>) options.registered(EngineOptionKeys.DISPLAY_MODE).type();
            mode = group().add(new ValueSelector<>(context(), style, style, modes.choices(options),
                    options.registered(EngineOptionKeys.DISPLAY_MODE)::text));
            mode.setPosition(LEFT, 280).setSize(WIDTH, HEIGHT)
                    .onChange(value -> options.set(EngineOptionKeys.DISPLAY_MODE, value));

            RangeType sizes = (RangeType) options.registered(INTERFACE_SIZE).type();
            size = group().add(new Slider(context(), sliderStyle, EOrientation.HORIZONTAL, sizes.min(), sizes.max()));
            size.setPosition(LEFT, 340).setSize(WIDTH, HEIGHT).setStep(sizes.step())
                    .onChange(value -> options.set(INTERFACE_SIZE, (float) value));
            show();
        }

        private void show() {
            version = options.version();
            mode.select(options.get(EngineOptionKeys.DISPLAY_MODE));
            size.setValue(options.get(INTERFACE_SIZE));
        }

        // @start region=confirm
        @Override
        protected void update() {
            // Undone by the player or by the end of the delay: the widgets show the values given back
            if (version != options.version())
                show();
            // The page is not updated under the question: it is asked once
            if (!options.unconfirmed().isEmpty())
                stack().open(new ConfirmOptionsScreen().setQuestion("Keep this display?"));
        }
        // @end

        @Override
        protected void unload() {
            style.unload();
            sliderStyle.unload();
        }
    }
}
