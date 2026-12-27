package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedSize;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EMarker;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EPalette;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.MarkerType;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.MarkerWidget;

/**
 * The options of Greenhouse2D, those of a second plugin beside {@link DemoOptions}: one to confirm, one of a type of the
 * game with its own widget. The scene reads them; none has an effect of its own.
 */
public final class GreenhouseOptions {
    private GreenhouseOptions() {}

    public static final String RULES_PAGE = "Greenhouse", VIEW_PAGE = "Greenhouse view";

    public static final Option<Integer> SEASON = Option.integer("greenhouse:season", 180, 60, 300)
            .label("Season").description("How long the next season lasts").page(RULES_PAGE)
            .valueText(seconds -> seconds + " s");
    public static final Option<Boolean> HINTS = Option.toggle("greenhouse:hints", true)
            .label("Hints").description("Writes what a validation does beside the selected bed").page(RULES_PAGE);
    public static final Option<EPalette> PALETTE = Option.choice("greenhouse:palette", EPalette.NORMAL)
            .label("Colors").description("The colors of the beds").page(VIEW_PAGE);
    // Too large, the player no longer sees the greenhouse as a whole: they say whether it suits them
    public static final Option<EBedSize> BED_SIZE = Option.choice("greenhouse:bed_size", EBedSize.SMALL)
            .label("Beds").description("How large the beds are").page(VIEW_PAGE).toConfirm();
    public static final Option<EMarker> MARKER = Option.of(Identifier.of(GreenhousePlugin.NAMESPACE, "marker"),
                    new MarkerType(), EMarker.WHITE)
            .label("Marker").description("The color of the frame around the selected bed").page(VIEW_PAGE);

    static void Register(EngineRegistry registry) {
        registry.options()
                .register(SEASON)
                .register(HINTS)
                .register(PALETTE)
                .register(BED_SIZE)
                .register(MARKER)
                .widget(MarkerType.class, (option, look, change) -> new MarkerWidget(look, change))
                // Between two pages of the demo, whose order stays its own
                .pages(DemoOptions.SUBTITLES_PAGE, RULES_PAGE, VIEW_PAGE);
    }
}
