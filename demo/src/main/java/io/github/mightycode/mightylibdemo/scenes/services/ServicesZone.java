package io.github.mightycode.mightylibdemo.scenes.services;

import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.services.RunningService;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import io.github.mightycode.mightylibdemo.main.TickCounterService;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_O;

/**
 * The services of the engine in their order of creation, with the plugin of each one, the sound in use (OpenAL, or
 * silent with -Dmightylib.sound=silent or without device) and the ticks counted by the demo service tick_counter,
 * whose overlay (bottom right, under the console) is shown while the zone is loaded. A key opens the page of the engine
 * in the browser of the player, by the link service.
 */
public final class ServicesZone {
    /** The key of the zone (GLFW_KEY_..., position), for the help of the scene. */
    public static final int OPEN_LINK = GLFW_KEY_O;

    private static final String PAGE = "https://github.com/MightyCode/Java-MightyLibrary";

    private final Engine engine;
    private final DemoZoneArea area;

    private TickCounterService tickCounter;
    private Text counter;
    private Text link;
    private long shownTicks;

    // rect = {left, top, width, height} in units of the world
    public ServicesZone(Engine engine, float[] rect) {
        this.engine = engine;
        area = new DemoZoneArea(rect);
    }

    public void launch() {
        area.launch();
        tickCounter = engine.service(TickCounterService.KEY);
        tickCounter.setOverlayShown(true);

        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Services of the engine");
        area.text(DemoZoneArea.MARGIN, 60, 20).setText(describe());
        link = area.text(DemoZoneArea.MARGIN, area.height() - 90, 22);
        link.setText("Page of the engine: not asked yet");
        counter = area.text(DemoZoneArea.MARGIN, area.height() - 50, 22);
        // Written at once: the same texts are shown at every visit (leakcheck compares their references)
        showTicks(tickCounter.getTicks());
    }

    private String describe() {
        StringBuilder text = new StringBuilder("In their order of creation:");
        int order = 0;
        for (RunningService running : engine.services()) {
            text.append("\n").append(++order).append(". ").append(running.key()).append(" : ")
                    .append(running.service().getClass().getSimpleName())
                    .append(" (plugin ").append(running.declaration().plugin()).append(")")
                    .append(running.isFallback() ? " - fallback" : "");
        }

        boolean silent = engine.sound().isSilent();
        text.append("\n\nSound: ").append(silent ? "silent, nothing is heard" : "OpenAL")
                .append("\nConsole: ").append(engine.console() != null ? "service present" : "none")
                .append("\ntick_counter created after the console: ").append(tickCounter.isAfterConsole());
        return text.toString();
    }

    public void update(KeyboardManager keyboard) {
        if (keyboard.keyPressed(OPEN_LINK))
            link.setText(engine.links().open(PAGE) ? "Page of the engine: opened in the browser"
                    : "Page of the engine, not opened: " + PAGE);

        // Every 10 ticks: the text is built again at each change
        long ticks = tickCounter.getTicks();
        if (ticks / 10 != shownTicks / 10)
            showTicks(ticks);
    }

    private void showTicks(long ticks) {
        shownTicks = ticks;
        counter.setText("Ticks counted by tick_counter: " + ticks);
    }

    public void display() {
        area.display();
    }

    // The overlay of the counter hidden again
    public void unload() {
        area.unload();
        if (tickCounter != null) {
            tickCounter.setOverlayShown(false);
            tickCounter = null;
        }
    }
}
