package io.github.mightycode.mightylibdemo.scenes.submarine;

import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.TextMenu;
import io.github.mightycode.mightylib.graphics.gui.TextMenuEntry;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylibdemo.main.ActionId;

/**
 * The menus of Submarine2D, one shown at a time: the pause, where the player chooses how the picture scrolls, and the
 * result. What an entry does is the scene's ({@link IChoices}).
 */
public final class SubmarineMenus {
    /** What the entries ask, called at the end of {@link #update}. */
    public interface IChoices {
        /** The dive goes on after the pause. */
        void resume();

        /** The scrolling by pixels of the window, or by virtual ones: the other one. */
        void switchScrolling();

        /** Another dive from its start. */
        void restart();

        /** Out of the scene. */
        void leave();
    }

    private static final int CENTER = SubmarineLevel.WIDTH / 2, TOP = 120, SPACING = 24;
    // The fire key also validates: a player who still shoots sees the result first
    private static final double RESULT_ALONE_SECONDS = 0.5;
    private static final Color4f SELECTED = new Color4f(1f, 0.85f, 0.35f, 1f);

    private final WindowContext context;
    private final Resources resources;
    private final TextMenu pause;
    private final TextMenuEntry scrolling;
    private final TextMenu result;
    // null: none
    private TextMenu shown;

    public SubmarineMenus(WindowContext context, Resources resources, IChoices choices) {
        this.context = context;
        this.resources = resources;
        pause = menu();
        pause.add("Resume", choices::resume);
        scrolling = pause.add(scrollingLabel(false), choices::switchScrolling);
        pause.add("Restart", choices::restart);
        pause.add("Menu of the demo", choices::leave);

        result = menu();
        result.add("Dive again", choices::restart);
        result.add("Menu of the demo", choices::leave);
    }

    private TextMenu menu() {
        TextMenu menu = new TextMenu(context);
        menu.setFont(EngineResources.PIXEL_FONT).setFontSize(SubmarineHud.SIZE).setSpacing(SPACING)
                .setPosition(CENTER, TOP)
                .setupActions(ActionId.SUBMARINE_UP, ActionId.SUBMARINE_DOWN, ActionId.SUBMARINE_FIRE, ActionId.ENTER)
                .setClickActions(ActionId.LEFT_CLICK)
                .setMoveSound(resources.getResource(SoundData.class, "menumove"))
                .setValidateSound(resources.getResource(SoundData.class, "menuvalidate"));
        menu.style().setTextColor(EGUIState.NORMAL, ColorList.White()).setTextColor(EGUIState.HOVERED, SELECTED)
                .setTextColor(EGUIState.PRESSED, SELECTED);
        return menu;
    }

    private static String scrollingLabel(boolean smooth) {
        return "Smooth scrolling: " + (smooth ? "on" : "off");
    }

    /** Shows the menu of the pause or of the result, on its first entry when it opens, and runs the entry validated. */
    public void update(SubmarineLevel level, boolean paused, boolean smooth) {
        boolean over = level.phase() == EDivePhase.RESULT && level.phaseSeconds() >= RESULT_ALONE_SECONDS;
        TextMenu menu = paused ? pause : over ? result : null;
        if (menu != shown) {
            shown = menu;
            if (menu != null)
                menu.select(menu.entries().get(0));
        }
        // Changed also from elsewhere: a command
        String label = scrollingLabel(smooth);
        if (!scrolling.label().equals(label))
            scrolling.setLabel(label);
        if (menu != null)
            menu.update();
    }

    public void display() {
        if (shown != null)
            shown.display();
    }

    public void unload() {
        pause.unload();
        result.unload();
    }

    /** The menu on the screen, null for none. */
    public TextMenu shown() {
        return shown;
    }
}
