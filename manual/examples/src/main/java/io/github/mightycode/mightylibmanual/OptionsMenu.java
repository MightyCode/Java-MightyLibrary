package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.EOrientation;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.Slider;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionType;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.IOptionWidget;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.OptionWidgetLook;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import io.github.mightycode.mightylib.sounds.SoundOptions;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

import java.awt.Color;
import java.util.function.Consumer;

/**
 * The example of the guide "Options of the player", for its screen: that of the engine opened from the pause, with a
 * text and a condition for its options, their order, a sound (assets/cards), and a type of options of the game with its
 * own widget.
 */
public class OptionsMenu extends Scene {
    // @start region=declare
    static final Option<Boolean> TIMED = Option.toggle("cards:turn.timed", false)
            .label("Timed turns").page("Game");
    static final Option<Integer> TURN_SECONDS = Option.integer("cards:turn.seconds", 30, 10, 90)
            .label("Length of a turn").description("Then the turn goes to the next player").page("Game")
            // What the player reads instead of the number
            .valueText(seconds -> seconds + " s")
            // Dimmed, and skipped by the selection, while it changes nothing
            .enabledWhen(values -> values.get(TIMED));
    // @end

    static final Option<Float> MUSIC_VOLUME = SoundOptions.volume("cards:sound.music").label("Music");

    // @start region=type
    /** The color of the back of the cards: a hue, from 0 to 350 by steps of 10. */
    static final class HueType implements OptionType<Integer> {
        @Override
        public Class<Integer> valueClass() {
            return Integer.class;
        }

        @Override
        public Object write(Integer hue) {
            return hue;
        }

        @Override
        public Integer read(Object json) {
            if (!(json instanceof Integer))
                throw new IllegalArgumentException(json + " is not a hue: an integer from 0 to 350");
            return constrain((Integer) json, IOptionValues.DEFAULTS);
        }

        @Override
        public Integer constrain(Integer hue, IOptionValues values) {
            return Math.max(0, Math.min(Math.round(hue / 10f) * 10, 350));
        }
    }

    static final Option<Integer> CARD_BACK = Option.of(Identifier.of("cards", "back"), new HueType(), 210)
            .label("Back of the cards").page("Game");
    // @end

    // @start region=widget
    /** A slider whose handle has the color chosen. */
    static final class HueWidget implements IOptionWidget<Integer> {
        private final ColorDrawable handle = new ColorDrawable(new Color4f(1, 1, 1, 1));
        private final SliderStyle style = new SliderStyle().setHandle(handle);
        private final Slider slider;

        HueWidget(Option<Integer> option, OptionWidgetLook look, Consumer<Integer> change) {
            slider = new Slider(look.context(), style, EOrientation.HORIZONTAL, 0, 350);
            // The screen writes the value, then calls show
            slider.setStep(10).onChange(hue -> change.accept((int) hue));
        }

        @Override
        public GUI element() {
            return slider;
        }

        @Override
        public void place(float x, float y, float width, float height) {
            slider.setPosition(x, y).setSize(width, height);
        }

        @Override
        public void show(Integer hue, IOptionValues values) {
            slider.setValue(hue);
            handle.setColor(EGUIState.NORMAL, new Color4f(Color.getHSBColor(hue / 360f, 0.7f, 0.9f)));
        }

        @Override
        public boolean showsText() {
            // The screen writes the number beside the slider
            return false;
        }

        @Override
        public void unload() {
            // The screen unloads the slider, not a style that is ours
            style.unload();
        }
    }
    // @end

    static final class CardsPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "cards";
        }

        @Override
        public void register(EngineRegistry registry) {
            // The sounds of the game: assets/cards/sounds
            registry.resources().classpath().add(new SoundLoader());

            // @start region=register
            registry.options()
                    .register(TIMED).register(TURN_SECONDS).register(CARD_BACK)
                    .widget(HueType.class, HueWidget::new);
            // @end

            // @start region=order
            registry.options().register(MUSIC_VOLUME, SoundOptions.nodeVolume("music"))
                    // In the page of the engine for the sound, just under its volume
                    .moveAfter(EngineOptionKeys.MASTER_VOLUME, MUSIC_VOLUME)
                    // Shown first; the other pages follow, those of a mod too
                    .pages("Game", EngineOptionKeys.DISPLAY_PAGE);
            // @end

            // @start region=look
            registry.screens().replace(OptionsScreen.IDENTIFIER, OptionsScreen.class,
                    () -> new OptionsScreen().setTitle("Settings").setMoveSound("card-move"),
                    "The settings of the game of cards");
            // @end
        }
    }

    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new CardsPlugin()).setGainTreePath("sounds/cards.gaintree");
    }

    // The sound of the screen of options: assets/cards/batchs/cards.batch
    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"cards"};
    }

    // @start region=pause
    @Override
    public void launch(String[] args) {
        screens().setPauseScreen(() -> new MenuScreen().setTitle("Pause")
                .add("Resume")
                .addKeepingOpen("Options", () -> screens().open(OptionsScreen.IDENTIFIER)));
    }
    // @end

    @Override
    public void display() {
        setVirtualScene();
        clear();
        setAndDisplayRealScene();
    }
}
