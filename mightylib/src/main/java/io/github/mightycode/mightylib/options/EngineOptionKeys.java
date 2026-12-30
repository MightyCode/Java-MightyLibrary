package io.github.mightycode.mightylib.options;

import io.github.mightycode.mightylib.graphics.color.PictureSettings;
import io.github.mightycode.mightylib.main.EWindowMode;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.main.internal.MainAccess.EDisplayChoices;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundOptions;

import java.util.List;

/**
 * The options of the engine, registered with their effect in every game: read and changed as those of a game
 * ({@code engine.options().set(EngineOptionKeys.MASTER_VOLUME, 0.5f)}). A plugin gives them another default
 * ({@code registry.options().defaultValue}), other bounds or another text ({@code replace}).
 */
public final class EngineOptionKeys {
    /** The page of the screen and of the mode of the window. */
    public static final String DISPLAY_PAGE = "Display";
    /** The page of the picture. */
    public static final String PICTURE_PAGE = "Picture";
    /** The page of the controls. */
    public static final String CONTROLS_PAGE = "Controls";

    /** The value of {@link #DISPLAY_MONITOR} that leaves the choice to the game (EngineConfig.setMonitorSelector). */
    public static final String AUTO_MONITOR = "auto";
    /** The value of {@link #DISPLAY_RESOLUTION} and of {@link #DISPLAY_REFRESH_RATE} that keeps those of the screen. */
    public static final String SCREEN_VALUE = "screen";

    private static final float STEP = 0.05f;
    private static final String SAME_AS_SCREEN = "Same as the screen";

    /**
     * How the main window is shown: in a window, over the whole screen, or in exclusive fullscreen; to confirm, of the
     * machine. Like the other options of this page, its default is the display of the game (EngineConfig.setDisplay);
     * none of them is registered after {@code EngineConfig.setPlayerDisplay(false)}. WindowContext.setDisplay called by
     * the game changes none of them, and holds until one of them changes.
     */
    public static final Option<EWindowMode> DISPLAY_MODE = Option.choice("mightylib:display.mode", EWindowMode.WINDOWED)
            .label("Window mode").description("In a window, over the whole screen, or in exclusive fullscreen")
            .valueText(EngineOptionKeys::ModeText).page(DISPLAY_PAGE).scope(EOptionScope.MACHINE).toConfirm();
    /**
     * The screen of the main window: its name, numbered when several screens have the same, or {@link #AUTO_MONITOR}; to
     * confirm, of the machine. A screen absent at the start is kept for a next run.
     */
    public static final Option<String> DISPLAY_MONITOR = Display("monitor", AUTO_MONITOR, EDisplayChoices.MONITORS)
            .label("Screen").description("The screen of the game")
            .valueText(screen -> screen.equals(AUTO_MONITOR) ? "Automatic" : screen);
    /**
     * The resolution of the exclusive fullscreen ({@code "1920x1080"}), or {@link #SCREEN_VALUE}; to confirm, of the
     * machine. One the screen does not have is kept, the one of the screen is used.
     */
    public static final Option<String> DISPLAY_RESOLUTION = Display("resolution", SCREEN_VALUE,
            EDisplayChoices.RESOLUTIONS)
            .label("Resolution").description("In exclusive fullscreen only")
            .valueText(resolution -> resolution.equals(SCREEN_VALUE) ? SAME_AS_SCREEN : resolution)
            .enabledWhen(EngineOptionKeys::IsExclusive);
    /**
     * The refresh rate of the exclusive fullscreen, in Hz ({@code "144"}), or {@link #SCREEN_VALUE}; to confirm, of the
     * machine. The choices are those of the resolution.
     */
    public static final Option<String> DISPLAY_REFRESH_RATE = Display("refresh_rate", SCREEN_VALUE,
            EDisplayChoices.REFRESH_RATES)
            .label("Refresh rate").description("In exclusive fullscreen only")
            .valueText(rate -> rate.equals(SCREEN_VALUE) ? SAME_AS_SCREEN : rate + " Hz")
            .enabledWhen(EngineOptionKeys::IsExclusive);
    /** The frames wait for the refresh of the screen; of the machine, kept without confirmation. */
    public static final Option<Boolean> VSYNC = Option.toggle("mightylib:display.vsync", false)
            .label("Vertical sync").description("No torn image, a little more delay")
            .page(DISPLAY_PAGE).scope(EOptionScope.MACHINE);

    /** The gamma of the picture: lighter above 1, darker below; of the machine. */
    public static final Option<Float> GAMMA = Picture("gamma", "Gamma", "Lighter above 1, darker below");
    /** The brightness of the picture: multiplies the colors; of the machine. */
    public static final Option<Float> BRIGHTNESS = Picture("brightness", "Brightness", "Multiplies the colors");
    /** The contrast of the picture: spreads the colors from the middle grey; of the machine. */
    public static final Option<Float> CONTRAST = Picture("contrast", "Contrast",
            "Spreads the colors from the middle grey");

    /** The volume of everything heard, from 0 to 1 ({@link ISoundService#setMasterVolume}). */
    public static final Option<Float> MASTER_VOLUME = SoundOptions.volume("mightylib:sound.volume")
            .label("Volume").description("The volume of all the sounds");
    /** Everything heard the same on both sides, the music too ({@link ISoundService#setMono}). */
    public static final Option<Boolean> MONO = Option.toggle("mightylib:sound.mono", false)
            .label("Mono sound").description("The same in both ears, the music too")
            .page(SoundOptions.PAGE);
    /** How far on their side the sounds go, from 0 to 1 ({@link ISoundService#setPanStrength}); no effect in mono. */
    public static final Option<Float> PAN_STRENGTH = Option.range("mightylib:sound.pan_strength",
                    ISoundService.DEFAULT_PAN_STRENGTH, 0f, 1f, STEP)
            .label("Left and right").description("How far on their side the sounds go; 0: all in the middle")
            .valueText(RangeType::Percent).page(SoundOptions.PAGE)
            .enabledWhen(values -> !values.get(MONO));
    /** Nothing heard while no window of the game has the focus ({@link ISoundService#setMutedWithoutFocus}). */
    public static final Option<Boolean> MUTED_WITHOUT_FOCUS = Option.toggle("mightylib:sound.muted_without_focus", false)
            .label("Mute in the background").description("No sound while another window is used")
            .page(SoundOptions.PAGE);

    /** The strength of every rumble of the gamepads, from 0 (none) to 1 (GamepadManager.setRumbleScale). */
    public static final Option<Float> RUMBLE = Option.range("mightylib:gamepads.rumble", 1f, 0f, 1f, STEP)
            .label("Rumble").description("The strength of the rumble of the gamepads")
            .valueText(RangeType::Percent).page(CONTROLS_PAGE);

    private EngineOptionKeys() {}

    private static String ModeText(EWindowMode mode) {
        switch (mode) {
            case FULLSCREEN:
                return "Exclusive fullscreen";
            case BORDERLESS:
                return "Borderless fullscreen";
            default:
                return "Window";
        }
    }

    // The other modes keep the resolution and the refresh rate of the screen
    private static boolean IsExclusive(IOptionValues values) {
        return values.get(DISPLAY_MODE) == EWindowMode.FULLSCREEN;
    }

    private static Option<String> Display(String path, String defaultValue, EDisplayChoices choices) {
        return Option.choice("mightylib:display." + path, defaultValue, values -> {
            Engine engine = Engine.currentOrNull();
            List<String> known = engine == null ? List.of() : MainAccess.engine().displayChoices(engine, choices, values);
            return known.isEmpty() ? List.of(defaultValue) : known;
        }).page(DISPLAY_PAGE).scope(EOptionScope.MACHINE).toConfirm();
    }

    private static Option<Float> Picture(String path, String label, String description) {
        return Option.range("mightylib:picture." + path, 1f, PictureSettings.MIN, PictureSettings.MAX, STEP)
                .label(label).description(description).page(PICTURE_PAGE).scope(EOptionScope.MACHINE);
    }
}
