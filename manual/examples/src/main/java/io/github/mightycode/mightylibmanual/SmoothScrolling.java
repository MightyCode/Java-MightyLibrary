package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.ESurfaceResolution;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.options.EOptionScope;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;

/**
 * The example of the guide "Pixel-perfect display", for its player: a pixel art game whose scrolling, by pixels of the
 * screen or by those of the picture, is an option.
 */
public final class SmoothScrolling {
    private SmoothScrolling() {}

    // @start region=option
    // Kept with this computer, not with the player: it suits a screen and a graphics card
    static final Option<Boolean> SMOOTH_SCROLLING = Option.toggle("scrolling:smooth", false)
            .label("Smooth scrolling").description("Moves the picture by pixels of the screen")
            .page(EngineOptionKeys.DISPLAY_PAGE).scope(EOptionScope.MACHINE);

    static final class DisplayPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "scrolling";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.options().register(SMOOTH_SCROLLING, SmoothScrolling::apply);
        }
    }

    // Called when the game starts, then each time the player changes it: seen at the next frame
    private static void apply(Engine engine, boolean smooth) {
        WindowContext window = engine.contexts().getMainWindow();
        // None in a test without window
        if (window != null)
            window.setSurfaceResolution(smooth ? ESurfaceResolution.WINDOW : ESurfaceResolution.VIRTUAL);
    }
    // @end

    public static EngineConfig config() {
        return Platformer.config().addPlugin(new DisplayPlugin());
    }
}
