package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.options.EOptionScope;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.RangeType;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.sounds.SoundOptions;
import io.github.mightycode.mightylibdemo.scenes.Submarine2D;

/**
 * The options of the demo, as a game declares its own: one of each type for its subtitles (SaveSlots2D, zone options),
 * the volume of two nodes of its gains (SoundMap2D, Sound2D) and the scrolling of Submarine2D. The screen of the options of the engine shows them all
 * (GUIWidgets2D, zone screens). Kept in options/ of the folder of the player.
 */
public final class DemoOptions {
    private DemoOptions() {}

    /** The colors of the subtitles, white first. */
    public enum ESubtitleColor { WHITE, YELLOW, CYAN }

    public static final String SUBTITLES_PAGE = "Subtitles";
    public static final int SMALLEST_SIZE = 14, BIGGEST_SIZE = 40;

    public static final Option<Boolean> SUBTITLES = Option.toggle("demo:subtitles.shown", true)
            .label("Subtitles").description("Writes what is said").page(SUBTITLES_PAGE);
    // Kept apart from the others: it suits the screen, not the player
    public static final Option<Integer> SUBTITLE_SIZE = Option.integer("demo:subtitles.size", 24, SMALLEST_SIZE,
            BIGGEST_SIZE).label("Size").description("Height of the subtitles, for this screen").page(SUBTITLES_PAGE)
            .scope(EOptionScope.MACHINE).valueText(size -> size + " px").enabledWhen(values -> values.get(SUBTITLES));
    public static final Option<Float> SUBTITLE_OPACITY = Option.range("demo:subtitles.opacity", 1f, 0.2f, 1f, 0.05f)
            .label("Opacity").description("Opacity of the subtitles").page(SUBTITLES_PAGE)
            .valueText(RangeType::Percent).enabledWhen(values -> values.get(SUBTITLES));
    public static final Option<ESubtitleColor> SUBTITLE_COLOR = Option.choice("demo:subtitles.color",
            ESubtitleColor.WHITE).label("Color").description("Color of the subtitles").page(SUBTITLES_PAGE)
            .enabledWhen(values -> values.get(SUBTITLES));

    public static final Option<Float> MUSIC_VOLUME = SoundOptions.volume("demo:sound.music").label("Music");
    public static final Option<Float> EFFECTS_VOLUME = SoundOptions.volume("demo:sound.sfx").label("Sounds");

    // Of the machine: it suits the screen and the graphics card
    public static final Option<Boolean> SMOOTH_SCROLLING = Option.toggle("demo:submarine.smooth_scrolling", false)
            .label("Smooth scrolling of the submarine")
            .description("The picture of Submarine2D moves by pixels of the screen, for a little more work of the card")
            .page(EngineOptionKeys.DISPLAY_PAGE).scope(EOptionScope.MACHINE);

    static void Register(EngineRegistry registry) {
        registry.options()
                .register(SUBTITLES)
                .register(SUBTITLE_SIZE)
                .register(SUBTITLE_OPACITY)
                .register(SUBTITLE_COLOR)
                .register(MUSIC_VOLUME, SoundOptions.nodeVolume("music"))
                .register(EFFECTS_VOLUME, SoundOptions.nodeVolume("sfx"))
                .register(SMOOTH_SCROLLING, Submarine2D::ApplySmoothScrolling)
                // In every screen of options: beside the volume of the engine, and before the pages of the engine
                .moveAfter(EngineOptionKeys.MASTER_VOLUME, MUSIC_VOLUME, EFFECTS_VOLUME)
                .pages(SUBTITLES_PAGE, SoundOptions.PAGE);
    }
}
