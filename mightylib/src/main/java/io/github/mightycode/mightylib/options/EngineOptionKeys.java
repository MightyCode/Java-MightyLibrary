package io.github.mightycode.mightylib.options;

import io.github.mightycode.mightylib.graphics.color.PictureSettings;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundOptions;

/**
 * The options of the engine, registered with their effect in every game: read and changed as those of a game
 * ({@code engine.options().set(EngineOptionKeys.MASTER_VOLUME, 0.5f)}). A plugin gives them another default
 * ({@code registry.options().defaultValue}), other bounds or another text ({@code replace}).
 */
public final class EngineOptionKeys {
    /** The page of the picture. */
    public static final String PICTURE_PAGE = "Picture";
    /** The page of the controls. */
    public static final String CONTROLS_PAGE = "Controls";

    private static final float STEP = 0.05f;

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
    /** How far on their side the sounds go, from 0 to 1 ({@link ISoundService#setPanStrength}). */
    public static final Option<Float> PAN_STRENGTH = Option.range("mightylib:sound.pan_strength",
                    ISoundService.DEFAULT_PAN_STRENGTH, 0f, 1f, STEP)
            .label("Left and right").description("How far on their side the sounds go; 0: the same in both ears")
            .page(SoundOptions.PAGE);
    /** Nothing heard while no window of the game has the focus ({@link ISoundService#setMutedWithoutFocus}). */
    public static final Option<Boolean> MUTED_WITHOUT_FOCUS = Option.toggle("mightylib:sound.muted_without_focus", false)
            .label("Mute in the background").description("No sound while another window is used")
            .page(SoundOptions.PAGE);

    /** The strength of every rumble of the gamepads, from 0 (none) to 1 (GamepadManager.setRumbleScale). */
    public static final Option<Float> RUMBLE = Option.range("mightylib:gamepads.rumble", 1f, 0f, 1f, STEP)
            .label("Rumble").description("The strength of the rumble of the gamepads").page(CONTROLS_PAGE);

    private EngineOptionKeys() {}

    private static Option<Float> Picture(String path, String label, String description) {
        return Option.range("mightylib:picture." + path, 1f, PictureSettings.MIN, PictureSettings.MAX, STEP)
                .label(label).description(description).page(PICTURE_PAGE).scope(EOptionScope.MACHINE);
    }
}
